package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.BufferedInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class LocalAuthAndLocaleFallbackAcceptanceTest {

    @Test
    fun localSignInSucceedsAgainstEphemeralServerWithoutGoogleOAuthConfigured() = runBlocking {
        val serverRepoDir = locateSourdoughServerDir()
        Assume.assumeNotNull(
            "Skipping live Python server acceptance test: sibling sourdough-server repo not present",
            serverRepoDir
        )
        val resolvedServerDir = serverRepoDir!!
        val tempDir = Files.createTempDirectory("crumb-local-auth-acc-").toFile()
        val tempDb = File(tempDir, "local_auth_acceptance.db")
        val freePort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val baseUrl = "http://127.0.0.1:$freePort"

        val process = ProcessBuilder(
            "python3",
            "-m",
            "sourdough_server",
            "--host",
            "127.0.0.1",
            "--port",
            freePort.toString(),
            "--db",
            tempDb.absolutePath,
            "--quiet"
        ).apply {
            directory(resolvedServerDir)
            redirectErrorStream(true)
            environment().remove("GOOGLE_CLIENT_ID")
            environment().remove("GOOGLE_CLIENT_IDS")
            environment()["CRUMB_ALLOW_DEV_MOCK_OAUTH"] = "false"
            environment()["CRUMB_AUTH_REQUIRED"] = "false"
            environment()["CRUMB_SESSION_SECRET"] = "junit-local-auth-acceptance-secret"
        }.start()

        val repo = BakeSyncRepository(
            ioDispatcher = Dispatchers.IO,
            connectTimeoutMs = 3_000,
            readTimeoutMs = 5_000
        )

        try {
            var healthy = false
            for (attempt in 0 until 40) {
                if (!process.isAlive) {
                    val output = process.inputStream.bufferedReader().readText()
                    error("Ephemeral sourdough_server exited early (code=${process.exitValue()}): $output")
                }
                val health = repo.checkHealth(baseUrl)
                if (health is BakeSyncResult.Success && health.data.schemaVersion == 4) {
                    assertFalse(
                        "Expected authConfigured=false when Google OAuth is unset",
                        health.data.authConfigured
                    )
                    healthy = true
                    break
                }
                delay(125L)
            }
            assertTrue("Ephemeral sourdough_server did not become healthy at $baseUrl", healthy)

            // Default blank-name fallback ("Crumb Baker") succeeds via /api/v1/auth/local
            val defaultLocalRes = repo.signInLocal(
                baseUrl = baseUrl,
                displayName = "Crumb Baker",
                email = "crumb.baker@local.crumb"
            )
            assertTrue("Expected signInLocal('Crumb Baker') to succeed, got $defaultLocalRes", defaultLocalRes is BakeSyncResult.Success)
            val defaultSession = (defaultLocalRes as BakeSyncResult.Success).data
            assertTrue(defaultSession.token.isNotBlank())
            assertEquals("Crumb Baker", defaultSession.user.displayName)
            assertEquals("crumb.baker@local.crumb", defaultSession.user.email)

            val meRes = repo.fetchMe(baseUrl, defaultSession.token)
            assertTrue("Expected fetchMe to accept local session token, got $meRes", meRes is BakeSyncResult.Success)
            assertEquals(defaultSession.user.userUuid, (meRes as BakeSyncResult.Success).data.userUuid)

            val lbRes = repo.fetchLeaderboard(baseUrl, period = "all", authToken = defaultSession.token)
            assertTrue("Expected fetchLeaderboard to accept local session token, got $lbRes", lbRes is BakeSyncResult.Success)

            // Custom display name succeeds and persists cleanly
            val customLocalRes = repo.signInLocal(
                baseUrl = baseUrl,
                displayName = "Marie Tartine",
                email = "marie.tartine@local.crumb"
            )
            assertTrue("Expected signInLocal('Marie Tartine') to succeed, got $customLocalRes", customLocalRes is BakeSyncResult.Success)
            val customSession = (customLocalRes as BakeSyncResult.Success).data
            assertEquals("Marie Tartine", customSession.user.displayName)
            assertEquals("marie.tartine@local.crumb", customSession.user.email)

            // Blank display name fails cleanly with 400 (guarded by ViewModel fallback in UI)
            val blankRes = repo.signInLocal(baseUrl = baseUrl, displayName = "   ")
            assertTrue("Expected blank display_name to fail with 400, got $blankRes", blankRes is BakeSyncResult.Failure)
            assertEquals(400, (blankRes as BakeSyncResult.Failure).httpStatus)

            // Google OAuth endpoint still rejects mock/unconfigured sign-in with 503
            val googleRes = repo.signInWithGoogle(baseUrl, "mock:sub|Alice|alice@local.crumb")
            assertTrue("Expected signInWithGoogle to fail when unconfigured, got $googleRes", googleRes is BakeSyncResult.Failure)
            assertEquals(503, (googleRes as BakeSyncResult.Failure).httpStatus)
        } finally {
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun viewModelSignInDevMockDefaultsBlankNameAndRoutesThroughSignInLocal() = runBlocking {
        // Verify ViewModel contract for blank-name fallback ("Crumb Baker") and custom names
        val mainDir = locateAppMainDir()
        val vmSource = File(mainDir, "java/com/sourdough/timer/ui/SourdoughViewModel.kt").readText()
        val signInDevMockBody = vmSource
            .substringAfter("fun signInDevMock(")
            .substringBefore("private suspend fun handleAuthResult(")
        assertTrue(
            "signInDevMock must default blank displayName to \"Crumb Baker\"",
            signInDevMockBody.contains("displayName.trim().ifEmpty { \"Crumb Baker\" }")
        )
        assertTrue(
            "signInDevMock must call syncRepository.signInLocal(...)",
            signInDevMockBody.contains("syncRepository.signInLocal(")
        )
        assertFalse(
            "signInDevMock must not call signInWithGoogleIdToken",
            signInDevMockBody.contains("signInWithGoogleIdToken(")
        )

        // Verify legacy-404 fallback in BakeSyncRepository.signInLocal also handles blank/custom names cleanly
        val observedRequests = mutableListOf<Pair<String, String>>()
        val legacyServer = LocalHttpCaptureServer { method, path, body ->
            observedRequests += path to body
            when {
                method == "POST" && path == "/api/v1/auth/local" ->
                    404 to """{"error":"Endpoint not found."}"""
                method == "POST" && path == "/api/v1/auth/google" ->
                    200 to """{"token":"legacy-tok","expires_at":"2027-01-01T00:00:00Z","user":{"user_uuid":"u-legacy","email":"crumb.baker@local.crumb","display_name":"Crumb Baker","avatar_url":"","leaderboard_opt_in":true,"family_id":null,"family_name":null}}"""
                else -> 404 to """{"error":"Not found"}"""
            }
        }
        legacyServer.start()
        try {
            val repo = BakeSyncRepository(ioDispatcher = Dispatchers.IO)
            val fallbackRes = repo.signInLocal(legacyServer.baseUrl, displayName = "   ")
            assertTrue("Expected 404 fallback to legacy dev mock endpoint to succeed, got $fallbackRes", fallbackRes is BakeSyncResult.Success)
            assertEquals(2, observedRequests.size)
            assertEquals("/api/v1/auth/local", observedRequests[0].first)
            assertEquals("/api/v1/auth/google", observedRequests[1].first)
            assertTrue(observedRequests[1].second.contains("Crumb Baker"))
            assertTrue(observedRequests[1].second.contains("crumb.baker@local.crumb"))
        } finally {
            legacyServer.stop()
        }
    }

    @Test
    fun appLanguageFromCodeAndFromLocaleFallBackToEnglishForUnsupportedLocales() {
        val codeExpectations = listOf(
            null to AppLanguage.EN,
            "" to AppLanguage.EN,
            "   " to AppLanguage.EN,
            "en" to AppLanguage.EN,
            "EN" to AppLanguage.EN,
            "en-US" to AppLanguage.EN,
            "es" to AppLanguage.EN,
            "de" to AppLanguage.EN,
            "ja" to AppLanguage.EN,
            "pt-BR" to AppLanguage.EN,
            "fr" to AppLanguage.FR,
            "FR" to AppLanguage.FR,
            "fr-FR" to AppLanguage.FR,
            "fr_CA" to AppLanguage.FR,
            " fr-CH " to AppLanguage.FR
        )
        for ((code, expected) in codeExpectations) {
            assertEquals(
                "AppLanguage.fromCode(${code.inspectForMsg()}) mismatch",
                expected,
                AppLanguage.fromCode(code)
            )
        }

        val localeExpectations = listOf(
            Locale("es", "ES") to AppLanguage.EN,
            Locale("de", "DE") to AppLanguage.EN,
            Locale("ja", "JP") to AppLanguage.EN,
            Locale("pt", "BR") to AppLanguage.EN,
            Locale.ENGLISH to AppLanguage.EN,
            Locale.US to AppLanguage.EN,
            Locale.ROOT to AppLanguage.EN,
            Locale.FRENCH to AppLanguage.FR,
            Locale.FRANCE to AppLanguage.FR,
            Locale.CANADA_FRENCH to AppLanguage.FR
        )
        for ((locale, expected) in localeExpectations) {
            assertEquals(
                "AppLanguage.fromLocale($locale) mismatch",
                expected,
                AppLanguage.fromLocale(locale)
            )
        }
    }

    @Test
    fun dataStoreMapValuesToStateDefaultsToEnglishOnUnsupportedLocaleAndResolvesFrenchLocale() {
        assertEquals(AppLanguage.EN, SourdoughState().lang)

        for (unsupported in listOf(
            Locale("es", "ES"),
            Locale("ja", "JP"),
            Locale("de", "DE"),
            Locale("pt", "BR"),
            Locale.US
        )) {
            assertEquals(
                "Expected EN when langCode=null for $unsupported",
                AppLanguage.EN,
                SourdoughDataStore.mapValuesToState(langCode = null, defaultLocale = unsupported).lang
            )
            assertEquals(
                "Expected EN when langCode='' for $unsupported",
                AppLanguage.EN,
                SourdoughDataStore.mapValuesToState(langCode = "   ", defaultLocale = unsupported).lang
            )
        }

        assertEquals(
            AppLanguage.FR,
            SourdoughDataStore.mapValuesToState(langCode = null, defaultLocale = Locale("fr", "FR")).lang
        )
        assertEquals(
            AppLanguage.FR,
            SourdoughDataStore.mapValuesToState(langCode = "", defaultLocale = Locale.CANADA_FRENCH).lang
        )

        // Explicit persisted preference takes precedence over device locale
        assertEquals(
            AppLanguage.EN,
            SourdoughDataStore.mapValuesToState(langCode = "en", defaultLocale = Locale.FRANCE).lang
        )
        assertEquals(
            AppLanguage.FR,
            SourdoughDataStore.mapValuesToState(langCode = "fr", defaultLocale = Locale("es", "ES")).lang
        )
        assertEquals(
            AppLanguage.EN,
            SourdoughDataStore.mapValuesToState(langCode = "es", defaultLocale = Locale.FRANCE).lang
        )
    }

    private fun String?.inspectForMsg(): String = if (this == null) "null" else "\"$this\""

    private fun locateSourdoughServerDir(): File? {
        val candidates = listOf(
            File("../sourdough-server"),
            File("/home/argan/sourdough-server")
        )
        return candidates.firstOrNull {
            it.isDirectory && File(it, "sourdough_server/__main__.py").isFile
        }
    }

    private fun locateAppMainDir(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main"),
            File("/home/argan/sourdough/app/src/main")
        )
        return candidates.firstOrNull { it.isDirectory && File(it, "AndroidManifest.xml").exists() }
            ?: error("Unable to locate app/src/main from user.dir=${System.getProperty("user.dir")}")
    }

    private class LocalHttpCaptureServer(
        private val handler: (method: String, path: String, body: String) -> Pair<Int, String>
    ) {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newCachedThreadPool()
        private val running = AtomicBoolean(false)

        val baseUrl: String get() = "http://127.0.0.1:${socket.localPort}"

        fun start() {
            running.set(true)
            executor.submit {
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.submit { handleClient(client) }
                }
            }
        }

        fun stop() {
            running.set(false)
            try {
                socket.close()
            } catch (_: Exception) {
            }
            executor.shutdownNow()
        }

        private fun handleClient(client: java.net.Socket) {
            client.use { conn ->
                val input = BufferedInputStream(conn.getInputStream())
                val requestLine = readLineCrLf(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1].substringBefore("?")

                var contentLength = 0
                while (true) {
                    val headerLine = readLineCrLf(input) ?: break
                    if (headerLine.isEmpty()) break
                    val colonIdx = headerLine.indexOf(':')
                    if (colonIdx > 0 && headerLine.substring(0, colonIdx).trim().equals("Content-Length", ignoreCase = true)) {
                        contentLength = headerLine.substring(colonIdx + 1).trim().toIntOrNull() ?: 0
                    }
                }
                val bodyBytes = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(bodyBytes, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
                val body = String(bodyBytes, 0, read, Charsets.UTF_8)

                val (status, jsonBody) = handler(method, path, body)
                val respBytes = jsonBody.toByteArray(Charsets.UTF_8)
                val reason = if (status == 200) "OK" else "Error"
                val header = "HTTP/1.1 $status $reason\r\n" +
                    "Content-Type: application/json; charset=utf-8\r\n" +
                    "Content-Length: ${respBytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                val out = conn.getOutputStream()
                out.write(header.toByteArray(Charsets.US_ASCII))
                out.write(respBytes)
                out.flush()
            }
        }

        private fun readLineCrLf(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) {
                    if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') {
                        sb.deleteCharAt(sb.length - 1)
                    }
                    return sb.toString()
                }
                sb.append(b.toChar())
            }
        }
    }
}
