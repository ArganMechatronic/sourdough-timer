package com.sourdough.timer.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

class BakeSyncRepository(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val connectTimeoutMs: Int = 5_000,
    private val readTimeoutMs: Int = 5_000,
    val googleWebClientId: String = ""
) {

    suspend fun checkHealth(baseUrl: String): BakeSyncResult<ServerHealthStatus> =
        withContext(ioDispatcher) {
            val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
            executeJsonRequest(
                endpointUrl = "$normalized/health",
                method = "GET",
                requestBody = null,
                authToken = null,
                parser = BakeJsonCodec::parseHealth
            )
        }

    suspend fun upsertBake(
        baseUrl: String,
        payload: BakeSyncPayload,
        authToken: String? = null
    ): BakeSyncResult<PersistedBakeRecord> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val encodedUuid = URLEncoder.encode(payload.bakeUuid, Charsets.UTF_8.name())
        val jsonBody = BakeJsonCodec.serializeBakePayload(payload)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes/$encodedUuid",
            method = "PUT",
            requestBody = jsonBody,
            authToken = authToken,
            parser = BakeJsonCodec::parsePersistedBake
        )
    }

    suspend fun submitBake(
        baseUrl: String,
        payload: BakeSyncPayload,
        authToken: String? = null
    ): BakeSyncResult<PersistedBakeRecord> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeBakePayload(payload)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes",
            method = "POST",
            requestBody = jsonBody,
            authToken = authToken,
            parser = BakeJsonCodec::parsePersistedBake
        )
    }

    suspend fun syncBakes(
        baseUrl: String,
        payloads: List<BakeSyncPayload>,
        authToken: String? = null
    ): BakeSyncResult<BatchSyncResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeBatchSync(payloads)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/bakes/sync",
            method = "POST",
            requestBody = jsonBody,
            authToken = authToken,
            parser = BakeJsonCodec::parseBatchSyncResponse
        )
    }

    suspend fun listBakes(
        baseUrl: String,
        authToken: String? = null
    ): BakeSyncResult<List<PersistedBakeRecord>> =
        withContext(ioDispatcher) {
            val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
            executeJsonRequest(
                endpointUrl = "$normalized/api/v1/bakes",
                method = "GET",
                requestBody = null,
                authToken = authToken,
                parser = BakeJsonCodec::parseBakeList
            )
        }

    suspend fun uploadBakePhoto(
        baseUrl: String,
        bakeUuid: String,
        photoBytes: ByteArray,
        mimeType: String = "image/jpeg",
        caption: String = "",
        authToken: String? = null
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
                if (!authToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                }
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
        pathOrUrl: String,
        authToken: String? = null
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
                if (!authToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                }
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
        limit: Int = 12,
        authToken: String? = null
    ): BakeSyncResult<BakeStatsResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val safeLimit = limit.coerceIn(1, 100)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/stats?limit=$safeLimit",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseStatsResponse
        )
    }

    suspend fun signInWithGoogle(
        baseUrl: String,
        idToken: String,
        displayName: String? = null,
        leaderboardOptIn: Boolean? = null
    ): BakeSyncResult<AuthSessionResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeGoogleAuthRequest(
            idToken = idToken,
            displayName = displayName,
            leaderboardOptIn = leaderboardOptIn
        )
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/auth/google",
            method = "POST",
            requestBody = jsonBody,
            authToken = null,
            parser = BakeJsonCodec::parseAuthSessionResponse
        )
    }

    suspend fun signInLocal(
        baseUrl: String,
        displayName: String,
        email: String? = null,
        leaderboardOptIn: Boolean? = null
    ): BakeSyncResult<AuthSessionResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeLocalAuthRequest(
            displayName = displayName,
            email = email,
            leaderboardOptIn = leaderboardOptIn
        )
        val localResult = executeJsonRequest(
            endpointUrl = "$normalized/api/v1/auth/local",
            method = "POST",
            requestBody = jsonBody,
            authToken = null,
            parser = BakeJsonCodec::parseAuthSessionResponse
        )
        if (localResult is BakeSyncResult.Failure &&
            localResult.httpStatus == HttpURLConnection.HTTP_NOT_FOUND
        ) {
            val cleanName = displayName.trim().ifEmpty { "Crumb Baker" }
            val cleanEmail = email?.trim()?.ifEmpty { null } ?: run {
                val slug = cleanName.lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), ".")
                    .trim('.')
                    .ifEmpty {
                        val digest = MessageDigest.getInstance("SHA-256")
                            .digest(cleanName.toByteArray(Charsets.UTF_8))
                        "baker-" + digest.take(6).joinToString("") { "%02x".format(Locale.ROOT, it) }
                    }
                "$slug@local.crumb"
            }
            val sub = cleanEmail.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "baker" }
            val mockToken = "mock:$sub|$cleanName|$cleanEmail"
            return@withContext signInWithGoogle(
                baseUrl = normalized,
                idToken = mockToken,
                displayName = cleanName,
                leaderboardOptIn = leaderboardOptIn
            )
        }
        localResult
    }

    suspend fun logout(
        baseUrl: String,
        authToken: String
    ): BakeSyncResult<Boolean> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/auth/logout",
            method = "POST",
            requestBody = "{}",
            authToken = authToken,
            parser = { true }
        )
    }

    suspend fun fetchMe(
        baseUrl: String,
        authToken: String
    ): BakeSyncResult<AuthUserProfile> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/me",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseMeResponse
        )
    }

    suspend fun updateMe(
        baseUrl: String,
        authToken: String,
        displayName: String? = null,
        leaderboardOptIn: Boolean? = null
    ): BakeSyncResult<AuthUserProfile> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = BakeJsonCodec.serializeUpdateProfileRequest(
            displayName = displayName,
            leaderboardOptIn = leaderboardOptIn
        )
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/me",
            method = "PUT",
            requestBody = jsonBody,
            authToken = authToken,
            parser = BakeJsonCodec::parseMeResponse
        )
    }

    suspend fun fetchLeaderboard(
        baseUrl: String,
        period: String = "all",
        authToken: String? = null
    ): BakeSyncResult<LeaderboardResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val safePeriod = when (period.lowercase()) {
            "7d", "30d", "all" -> period.lowercase()
            else -> "all"
        }
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/leaderboard?period=$safePeriod",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseLeaderboardResponse
        )
    }

    suspend fun fetchUserStats(
        baseUrl: String,
        userUuid: String,
        authToken: String? = null
    ): BakeSyncResult<UserStatsResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val encodedUuid = URLEncoder.encode(userUuid.trim(), Charsets.UTF_8.name())
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/users/$encodedUuid/stats",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseUserStatsResponse
        )
    }

    suspend fun createFamily(
        baseUrl: String,
        authToken: String,
        name: String
    ): BakeSyncResult<FamilyInfo> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = "{\"name\":${BakeJsonCodec.quoteString(name.trim())}}"
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families",
            method = "POST",
            requestBody = jsonBody,
            authToken = authToken,
            parser = { body ->
                BakeJsonCodec.parseFamilyResponse(body)
                    ?: throw IllegalArgumentException("Missing 'family' in response.")
            }
        )
    }

    suspend fun joinFamily(
        baseUrl: String,
        authToken: String,
        inviteCode: String
    ): BakeSyncResult<FamilyInfo> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val jsonBody = "{\"invite_code\":${BakeJsonCodec.quoteString(inviteCode.trim())}}"
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families/join",
            method = "POST",
            requestBody = jsonBody,
            authToken = authToken,
            parser = { body ->
                BakeJsonCodec.parseFamilyResponse(body)
                    ?: throw IllegalArgumentException("Missing 'family' in response.")
            }
        )
    }

    suspend fun fetchCurrentFamily(
        baseUrl: String,
        authToken: String
    ): BakeSyncResult<FamilyInfo?> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families/current",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseFamilyResponse
        )
    }

    suspend fun leaveFamily(
        baseUrl: String,
        authToken: String
    ): BakeSyncResult<Boolean> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families/leave",
            method = "POST",
            requestBody = "{}",
            authToken = authToken,
            parser = { true }
        )
    }

    suspend fun fetchFamilyBakes(
        baseUrl: String,
        authToken: String
    ): BakeSyncResult<FamilyBakesResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families/current/bakes",
            method = "GET",
            requestBody = null,
            authToken = authToken,
            parser = BakeJsonCodec::parseFamilyBakesResponse
        )
    }

    suspend fun performFamilyBakeAction(
        baseUrl: String,
        authToken: String,
        bakeUuid: String,
        request: FamilyBakeActionRequest
    ): BakeSyncResult<FamilyBakeActionResponse> = withContext(ioDispatcher) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(baseUrl)
        val encodedUuid = URLEncoder.encode(bakeUuid.trim(), Charsets.UTF_8.name())
        val jsonBody = BakeJsonCodec.serializeFamilyBakeAction(request)
        executeJsonRequest(
            endpointUrl = "$normalized/api/v1/families/current/bakes/$encodedUuid/actions",
            method = "POST",
            requestBody = jsonBody,
            authToken = authToken,
            parser = BakeJsonCodec::parseFamilyBakeActionResponse
        )
    }

    private fun <T> executeJsonRequest(
        endpointUrl: String,
        method: String,
        requestBody: String?,
        authToken: String? = null,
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
                if (!authToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                }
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
                val conflictBake = if (status == HttpURLConnection.HTTP_CONFLICT) {
                    BakeJsonCodec.parseConflictBake(bodyText)
                } else {
                    null
                }
                BakeSyncResult.Failure(
                    message = serverMessage,
                    httpStatus = status,
                    isOffline = false,
                    conflictBake = conflictBake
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
