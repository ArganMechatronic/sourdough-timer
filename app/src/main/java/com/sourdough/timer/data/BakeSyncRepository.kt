package com.sourdough.timer.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class BakeSyncRepository(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = 5_000,
    private val readTimeoutMs: Int = 5_000
) {

    suspend fun checkHealth(baseUrl: String): BakeSyncResult<ServerHealthStatus> =
        withContext(ioDispatcher) {
            val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
            executeJsonRequest(
                endpointUrl = "$normalized/health",
                method = "GET",
                requestBody = null,
                parser = BakeJsonCodec::parseHealth
            )
        }

    suspend fun upsertBake(
        baseUrl: String,
        payload: BakeSyncPayload
    ): BakeSyncResult<PersistedBakeRecord> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val encodedUuid = URLEncoder.encode(payload.bakeUuid, Charsets.UTF_8.name())
        val jsonBody = BakeJsonCodec.serializeBakePayload(payload)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes/$encodedUuid",
            method = "PUT",
            requestBody = jsonBody,
            parser = BakeJsonCodec::parsePersistedBake
        )
    }

    suspend fun submitBake(
        baseUrl: String,
        payload: BakeSyncPayload
    ): BakeSyncResult<PersistedBakeRecord> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeBakePayload(payload)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes",
            method = "POST",
            requestBody = jsonBody,
            parser = BakeJsonCodec::parsePersistedBake
        )
    }

    suspend fun syncBakes(
        baseUrl: String,
        payloads: List<BakeSyncPayload>
    ): BakeSyncResult<BatchSyncResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeBatchSync(payloads)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes/sync",
            method = "POST",
            requestBody = jsonBody,
            parser = BakeJsonCodec::parseBatchSyncResponse
        )
    }

    suspend fun listBakes(baseUrl: String): BakeSyncResult<List<PersistedBakeRecord>> =
        withContext(ioDispatcher) {
            val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
            executeJsonRequest(
                endpointUrl = "$normalized/api/v1/bakes",
                method = "GET",
                requestBody = null,
                parser = BakeJsonCodec::parseBakeList
            )
        }

    suspend fun uploadBakePhoto(
        baseUrl: String,
        bakeUuid: String,
        photoBytes: ByteArray,
        mimeType: String = "image/jpeg",
        caption: String = ""
    ): BakeSyncResult<UploadedPhotoRecord> = withContext(ioDispatcher) {
        if (photoBytes.isEmpty()) {
            return@withContext BakeSyncResult.Failure(
                message = "Photo payload must not be empty.",
                httpStatus = null,
                isOffline = false
            )
        }
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val encodedUuid = URLEncoder.encode(bakeUuid.trim(), Charsets.UTF_8.name())
        val query = if (caption.isNotBlank()) {
            "?caption=${URLEncoder.encode(caption.trim(), Charsets.UTF_8.name())}"
        } else {
            ""
        }
        val endpointUrl = "$normalized/api/v1/bakes/$encodedUuid/photo$query"
        var connection: HttpURLConnection? = null
        try {
            val url = URL(endpointUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", mimeType.ifBlank { "image/jpeg" })
                setFixedLengthStreamingMode(photoBytes.size)
                outputStream.use { out ->
                    out.write(photoBytes)
                    out.flush()
                }
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (status in 200..299) {
                BakeSyncResult.Success(
                    data = BakeJsonCodec.parseUploadedPhoto(bodyText),
                    httpStatus = status
                )
            } else {
                val serverMessage = BakeJsonCodec.parseErrorMessage(bodyText)
                    ?: bodyText.ifBlank { "HTTP $status" }
                BakeSyncResult.Failure(
                    message = serverMessage,
                    httpStatus = status,
                    isOffline = false
                )
            }
        } catch (exc: IOException) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unable to reach local server",
                httpStatus = null,
                isOffline = true
            )
        } catch (exc: Exception) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unexpected photo upload error",
                httpStatus = null,
                isOffline = false
            )
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun fetchBakePhotoBytes(
        baseUrl: String,
        pathOrUrl: String
    ): BakeSyncResult<ByteArray> = withContext(ioDispatcher) {
        val trimmedPath = pathOrUrl.trim()
        if (trimmedPath.isEmpty()) {
            return@withContext BakeSyncResult.Failure(
                message = "Photo URL must not be blank.",
                httpStatus = null,
                isOffline = false
            )
        }
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val endpointUrl = if (trimmedPath.startsWith("http://", ignoreCase = true) ||
            trimmedPath.startsWith("https://", ignoreCase = true)
        ) {
            trimmedPath
        } else {
            "$normalized/${trimmedPath.trimStart('/')}"
        }
        var connection: HttpURLConnection? = null
        try {
            val url = URL(endpointUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                setRequestProperty("Accept", "image/*")
            }

            val status = connection.responseCode
            if (status in 200..299) {
                val bytes = connection.inputStream.use { it.readBytes() }
                BakeSyncResult.Success(data = bytes, httpStatus = status)
            } else {
                val errText = connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val serverMessage = BakeJsonCodec.parseErrorMessage(errText)
                    ?: errText.ifBlank { "HTTP $status" }
                BakeSyncResult.Failure(
                    message = serverMessage,
                    httpStatus = status,
                    isOffline = false
                )
            }
        } catch (exc: IOException) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unable to reach local server",
                httpStatus = null,
                isOffline = true
            )
        } catch (exc: Exception) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unexpected photo download error",
                httpStatus = null,
                isOffline = false
            )
        } finally {
            connection?.disconnect()
        }
    }

    suspend fun fetchStats(
        baseUrl: String,
        limit: Int = 12
    ): BakeSyncResult<BakeStatsResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val safeLimit = limit.coerceIn(1, 100)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/stats?limit=$safeLimit",
            method = "GET",
            requestBody = null,
            parser = BakeJsonCodec::parseStatsResponse
        )
    }

    private fun <T> executeJsonRequest(
        endpointUrl: String,
        method: String,
        requestBody: String?,
        parser: (String) -> T
    ): BakeSyncResult<T> {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(endpointUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                useCaches = false
                setRequestProperty("Accept", "application/json")
                if (requestBody != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    val bytes = requestBody.toByteArray(Charsets.UTF_8)
                    setFixedLengthStreamingMode(bytes.size)
                    outputStream.use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                }
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val bodyText = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (status in 200..299) {
                val parsed = parser(bodyText)
                BakeSyncResult.Success(data = parsed, httpStatus = status)
            } else {
                val serverMessage = BakeJsonCodec.parseErrorMessage(bodyText)
                    ?: bodyText.ifBlank { "HTTP $status" }
                BakeSyncResult.Failure(
                    message = serverMessage,
                    httpStatus = status,
                    isOffline = false
                )
            }
        } catch (exc: IOException) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unable to reach local server",
                httpStatus = null,
                isOffline = true
            )
        } catch (exc: Exception) {
            BakeSyncResult.Failure(
                message = exc.message ?: "Unexpected sync error",
                httpStatus = null,
                isOffline = false
            )
        } finally {
            connection?.disconnect()
        }
    }
}
