package com.sourdough.timer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

sealed class AmbientTempResult {
    data class SensorReading(val tempC: Double) : AmbientTempResult()
    data class WeatherReading(
        val outdoorTempC: Double,
        val estimatedKitchenTempC: Double,
        val hourlyForecast: List<HourlyTempForecast> = emptyList()
    ) : AmbientTempResult()
    data object PermissionRequired : AmbientTempResult()
    data class Unavailable(val reason: String) : AmbientTempResult()
}

/**
 * Pure-Kotlin helper that probes an on-device ambient temperature sensor first
 * (`Sensor.TYPE_AMBIENT_TEMPERATURE`, when hardware exposes it) and otherwise
 * fetches local outdoor temperature from Open-Meteo using coarse location to
 * propose an indoor kitchen fermentation temperature.
 */
object AmbientTemperatureRepository {

    private const val SENSOR_TIMEOUT_MS = 1_500L
    private const val LOCATION_TIMEOUT_MS = 5_000L
    private const val HTTP_TIMEOUT_MS = 6_000

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    fun hasAmbientTemperatureSensor(context: Context): Boolean {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        return sm.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null
    }

    suspend fun detectTemperature(context: Context): AmbientTempResult {
        // 1. Try hardware ambient air temperature sensor if exposed by the device
        val sensorTemp = readAmbientSensorOnce(context)
        if (sensorTemp != null && sensorTemp.isFinite() && sensorTemp in 5.0..45.0) {
            return AmbientTempResult.SensorReading(
                tempC = ScalingCalculator.clampAmbientTempC(sensorTemp)
            )
        }

        // 2. Otherwise require coarse location for local Open-Meteo weather lookup
        if (!hasLocationPermission(context)) {
            return AmbientTempResult.PermissionRequired
        }

        val location = resolveCoarseLocation(context)
            ?: return AmbientTempResult.Unavailable("location_unavailable")

        val weather = fetchOpenMeteoWeather(location.latitude, location.longitude)
            ?: return AmbientTempResult.Unavailable("weather_unavailable")

        val estimatedKitchen = ScalingCalculator.estimateKitchenTempFromOutdoor(weather.currentTempC)
        return AmbientTempResult.WeatherReading(
            outdoorTempC = weather.currentTempC,
            estimatedKitchenTempC = estimatedKitchen,
            hourlyForecast = weather.hourlyForecast
        )
    }

    private suspend fun readAmbientSensorOnce(context: Context): Double? {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) ?: return null

        return withTimeoutOrNull(SENSOR_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent?) {
                        val raw = event?.values?.firstOrNull()?.toDouble()
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(raw)
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                val registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                if (!registered) {
                    if (cont.isActive) cont.resume(null)
                } else {
                    cont.invokeOnCancellation { sm.unregisterListener(listener) }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveCoarseLocation(context: Context): Location? = withContext(Dispatchers.Main) {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        // Fast path: pick freshest cached fix from any available provider
        val bestCached = providers.mapNotNull { provider ->
            try {
                lm.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            }
        }.maxByOrNull { it.time }

        if (bestCached != null) return@withContext bestCached

        // Active single-shot coarse fix on API 30+ if no cached fix exists
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val activeProvider = providers.firstOrNull { provider ->
                try {
                    lm.isProviderEnabled(provider)
                } catch (_: Exception) {
                    false
                }
            } ?: return@withContext null

            return@withContext withTimeoutOrNull(LOCATION_TIMEOUT_MS) {
                suspendCancellableCoroutine { cont ->
                    val signal = CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    try {
                        lm.getCurrentLocation(
                            activeProvider,
                            signal,
                            ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) cont.resume(loc)
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        }

        null
    }

    data class OpenMeteoWeather(
        val currentTempC: Double,
        val hourlyForecast: List<HourlyTempForecast>
    )

    suspend fun fetchOpenMeteoTemperatureC(latitude: Double, longitude: Double): Double? =
        fetchOpenMeteoWeather(latitude, longitude)?.currentTempC

    suspend fun fetchOpenMeteoWeather(latitude: Double, longitude: Double): OpenMeteoWeather? =
        withContext(Dispatchers.IO) {
            val urlStr = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m&hourly=temperature_2m&forecast_hours=12&timeformat=unixtime",
                latitude,
                longitude
            )
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = HTTP_TIMEOUT_MS
                    readTimeout = HTTP_TIMEOUT_MS
                    setRequestProperty("Accept", "application/json")
                }
                if (conn.responseCode !in 200..299) return@withContext null
                val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
                    it.readText()
                }
                parseOpenMeteoWeather(body)
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    /**
     * Pure-Kotlin parser for Open-Meteo `current=temperature_2m` + `hourly=temperature_2m`
     * JSON response without relying on Android `org.json` (safe in JVM unit tests).
     */
    internal fun parseOpenMeteoWeather(json: String): OpenMeteoWeather? {
        val currentTemp = parseOpenMeteoTemperatureC(json) ?: return null
        val hourlyForecast = parseHourlyForecast(json)
        return OpenMeteoWeather(
            currentTempC = currentTemp,
            hourlyForecast = hourlyForecast
        )
    }

    internal fun parseHourlyForecast(json: String): List<HourlyTempForecast> {
        val section = extractJsonObject(json, "\"hourly\"") ?: return emptyList()
        val timeArray = extractJsonArray(section, "\"time\"") ?: return emptyList()
        val tempArray = extractJsonArray(section, "\"temperature_2m\"") ?: return emptyList()

        val times = Regex("""-?\d+""").findAll(timeArray)
            .mapNotNull { it.value.toLongOrNull() }
            .toList()
        val temps = Regex("""-?\d+(?:\.\d+)?""").findAll(tempArray)
            .mapNotNull { it.value.toDoubleOrNull()?.takeIf(Double::isFinite) }
            .toList()

        val count = minOf(times.size, temps.size)
        if (count == 0) return emptyList()

        return buildList(count) {
            for (i in 0 until count) {
                val rawTime = times[i]
                val epochMs = if (rawTime in 1L..9_999_999_999L) rawTime * 1000L else rawTime
                val kitchenTemp = ScalingCalculator.estimateKitchenTempFromOutdoor(temps[i])
                add(HourlyTempForecast(epochMs = epochMs, kitchenTempC = kitchenTemp))
            }
        }
    }

    private fun extractJsonObject(json: String, keyToken: String): String? {
        val keyIdx = json.indexOf(keyToken)
        if (keyIdx < 0) return null
        val colonIdx = json.indexOf(':', keyIdx + keyToken.length)
        if (colonIdx < 0) return null
        val braceIdx = json.indexOf('{', colonIdx)
        if (braceIdx < 0) return null
        var depth = 0
        for (i in braceIdx until json.length) {
            when (json[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return json.substring(braceIdx, i + 1)
                }
            }
        }
        return null
    }

    private fun extractJsonArray(json: String, keyToken: String): String? {
        val keyIdx = json.indexOf(keyToken)
        if (keyIdx < 0) return null
        val colonIdx = json.indexOf(':', keyIdx + keyToken.length)
        if (colonIdx < 0) return null
        val bracketIdx = json.indexOf('[', colonIdx)
        if (bracketIdx < 0) return null
        var depth = 0
        for (i in bracketIdx until json.length) {
            when (json[i]) {
                '[' -> depth++
                ']' -> {
                    depth--
                    if (depth == 0) return json.substring(bracketIdx, i + 1)
                }
            }
        }
        return null
    }

    /**
     * Pure-Kotlin parser for Open-Meteo `current=temperature_2m` JSON response
     * without relying on Android `org.json` (safe in JVM unit tests).
     */
    internal fun parseOpenMeteoTemperatureC(json: String): Double? {
        // Match the `"current":{...}` object so `"current_units":{"temperature_2m":"°C"}` is ignored
        val section = extractJsonObject(json, "\"current\"") ?: return null
        val match = Regex(""""temperature_2m"\s*:\s*(-?\d+(?:\.\d+)?)""").find(section)
            ?: return null
        return match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() }
    }
}
