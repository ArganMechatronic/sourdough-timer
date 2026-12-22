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
