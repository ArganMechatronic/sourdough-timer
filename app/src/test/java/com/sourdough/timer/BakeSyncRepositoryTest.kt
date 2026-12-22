package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeJsonCodec
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncPayload
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.DEFAULT_SERVER_BASE_URL
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.TimerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class BakeSyncRepositoryTest {

    @Test
    fun bakeJsonCodecRoundTripsPayloadBatchAndErrorMessages() {
        val payload = BakeSyncPayload(
            bakeUuid = "uuid-abc-123",
            breadCooked = "Country \"Rye\" Loaf\nBatch 1",
            date = "2026-12-22T07:30:00Z",
            weightGrams = 1165,
            prepTimeMinutes = 420,
            loafCount = 1,
            flourGrams = 600,
            slot = 2,
            bakeStage = BakeStage.BAKING.code,
            ovenPhase = OvenPhase.OPEN.code,
            timerStatus = TimerStatus.RUNNING.code,
            accumulatedPrepMs = 24_000_000L,
            fridgeStartMs = 1_700_000_000_000L,
            stageStartMs = 1_700_030_000_000L,
            pausedElapsedMs = 0L,
            checkedSteps = listOf(1, 2, 21),
            checkedIngredients = listOf("flour", "salt"),
            notes = "Crispy crust"
        )

        val payloadJson = BakeJsonCodec.serializeBakePayload(payload)
        assertTrue(payloadJson.contains("\"bake_uuid\":\"uuid-abc-123\""))
        assertTrue(payloadJson.contains("\"oven_phase\":\"open\""))
        assertTrue(payloadJson.contains("\"checked_steps\":[1,2,21]"))
        assertTrue(payloadJson.contains("\"checked_ingredients\":[\"flour\",\"salt\"]"))

        val batchJson = BakeJsonCodec.serializeBatchSync(listOf(payload))
        assertTrue(batchJson.startsWith("{\"bakes\":["))

        val serverRecordJson = """
            {
              "id": 7,
              "bake_uuid": "uuid-abc-123",
              "bread_cooked": "Country \"Rye\" Loaf\nBatch 1",
              "date": "2026-12-22T07:30:00Z",
              "weight_grams": 1165,
              "prep_time_minutes": 420,
              "loaf_count": 1,
              "flour_grams": 600,
              "slot": 2,
              "bake_stage": "baking",
              "oven_phase": "open",
              "timer_status": "running",
              "accumulated_prep_ms": 24000000,
              "fridge_start_ms": 1700000000000,
              "stage_start_ms": 1700030000000,
              "paused_elapsed_ms": 0,
              "checked_steps": [1, 2, 21],
              "checked_ingredients": ["flour", "salt"],
              "notes": "Crispy crust",
              "created_at": "2026-12-22T07:30:00Z",
              "updated_at": "2026-12-22T07:31:00Z"
            }
        """.trimIndent()

        val parsed = BakeJsonCodec.parsePersistedBake(serverRecordJson)
        assertEquals(7, parsed.id)
        assertEquals("uuid-abc-123", parsed.bakeUuid)
        assertEquals("Country \"Rye\" Loaf\nBatch 1", parsed.breadCooked)
        assertEquals(1165, parsed.weightGrams)
        assertEquals(420, parsed.prepTimeMinutes)
        assertEquals(600, parsed.flourGrams)
        assertEquals(2, parsed.slot)
        assertEquals("baking", parsed.bakeStage)
        assertEquals("open", parsed.ovenPhase)
        assertEquals("running", parsed.timerStatus)
        assertEquals(24_000_000L, parsed.accumulatedPrepMs)
        assertEquals(1_700_000_000_000L, parsed.fridgeStartMs)
        assertEquals(1_700_030_000_000L, parsed.stageStartMs)
        assertEquals(listOf(1, 2, 21), parsed.checkedSteps)
        assertEquals(listOf("flour", "salt"), parsed.checkedIngredients)
        assertEquals("Crispy crust", parsed.notes)
        assertEquals("2026-12-22T07:31:00Z", parsed.updatedAt)

        val health = BakeJsonCodec.parseHealth("""{"status":"ok","schema_version":2}""")
        assertEquals("ok", health.status)
        assertEquals(2, health.schemaVersion)

        val batchResp = BakeJsonCodec.parseBatchSyncResponse(
            """{"bakes":[$serverRecordJson],"synced_count":1}"""
        )
        assertEquals(1, batchResp.syncedCount)
        assertEquals(1, batchResp.bakes.size)
        assertEquals("uuid-abc-123", batchResp.bakes.first().bakeUuid)

        assertEquals("Invalid stage", BakeJsonCodec.parseErrorMessage("""{"error":"Invalid stage"}"""))
        assertNull(BakeJsonCodec.parseErrorMessage("not-json"))
    }

    @Test
    fun normalizeBaseUrlHandlesMissingSchemeTrailingSlashesAndBlankInput() {
        assertEquals(DEFAULT_SERVER_BASE_URL, BakeSyncFormatter.normalizeBaseUrl(""))
        assertEquals(DEFAULT_SERVER_BASE_URL, BakeSyncFormatter.normalizeBaseUrl("   "))
        assertEquals("http://192.168.1.50:8765", BakeSyncFormatter.normalizeBaseUrl(" 192.168.1.50:8765/ "))
        assertEquals("http://10.0.2.2:8765", BakeSyncFormatter.normalizeBaseUrl("http://10.0.2.2:8765///"))
        assertEquals("https://crumb.local:8443", BakeSyncFormatter.normalizeBaseUrl("https://crumb.local:8443/"))
    }

    @Test
    fun buildBakeRecordMapsMultiBakeFieldsAndBreadNameFallback() {
        val t0 = 1_700_000_000_000L
        val namedBake = BakeSession(
            id = "bake-2",
            slot = 3,
            name = "  Weekend Rye  ",
            flourGrams = 1000,
            loafCount = 2,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.UPSIDE_DOWN,
            fridgeStartTimestamp = t0 - 10 * 3_600_000L,
            accumulatedPrepMs = 18_000_000L,
            checkedIngredients = setOf("water", "flour"),
            status = TimerStatus.PAUSED,
            startTimestamp = t0 - 42 * 60_000L,
            pausedElapsedMs = 42 * 60_000L,
            checkedIds = setOf(22, 21),
            serverUuid = "fixed-uuid-999"
        )

        val namedPayload = BakeSyncFormatter.buildBakeRecord(namedBake, AppLanguage.EN, t0)
        assertEquals("fixed-uuid-999", namedPayload.bakeUuid)
        assertEquals("Weekend Rye", namedPayload.breadCooked)
        assertEquals(1942, namedPayload.weightGrams)
        assertEquals(2, namedPayload.loafCount)
        assertEquals(1000, namedPayload.flourGrams)
        assertEquals(3, namedPayload.slot)
        assertEquals("baking", namedPayload.bakeStage)
        assertEquals("upside_down", namedPayload.ovenPhase)
        assertEquals("paused", namedPayload.timerStatus)
        assertEquals(18_000_000L, namedPayload.accumulatedPrepMs)
        assertEquals(t0 - 10 * 3_600_000L, namedPayload.fridgeStartMs)
        assertEquals(t0 - 42 * 60_000L, namedPayload.stageStartMs)
        assertEquals(42 * 60_000L, namedPayload.pausedElapsedMs)
        assertEquals(listOf(21, 22), namedPayload.checkedSteps)
        assertEquals(listOf("flour", "water"), namedPayload.checkedIngredients)
        assertEquals((18_000_000L + 42 * 60_000L) / 60_000L, namedPayload.prepTimeMinutes.toLong())

        val unnamedBake = BakeSession(
            id = "bake-1",
            slot = 0,
            name = "   ",
            flourGrams = 600,
            loafCount = 1,
            bakeStage = BakeStage.FIRST_SHAPING,
            status = TimerStatus.IDLE,
            serverUuid = ""
        )
        val enUnnamed = BakeSyncFormatter.buildBakeRecord(unnamedBake, AppLanguage.EN, t0)
        val frUnnamed = BakeSyncFormatter.buildBakeRecord(unnamedBake, AppLanguage.FR, t0)
        assertTrue(enUnnamed.bakeUuid.isNotBlank())
        assertEquals("Country Sourdough • 600g", enUnnamed.breadCooked)
        assertEquals("Pain au levain • 600g", frUnnamed.breadCooked)
    }

    @Test
    fun repositoryEndpointsCommunicateWithHttpServerAndHandleFailures() = runBlocking {
        val capturedRequests = mutableListOf<Triple<String, String, String>>()
        var failNextWith400 = false

        val storedRecordJson = { uuid: String, bread: String, stage: String ->
            """
            {
              "id": 1,
              "bake_uuid": "$uuid",
              "bread_cooked": "$bread",
              "date": "2026-12-22T08:00:00Z",
              "weight_grams": 971,
              "prep_time_minutes": 120,
              "loaf_count": 1,
              "flour_grams": 500,
              "slot": 0,
              "bake_stage": "$stage",
              "oven_phase": "closed",
              "timer_status": "running",
              "accumulated_prep_ms": 0,
              "fridge_start_ms": null,
              "stage_start_ms": 1700000000000,
              "paused_elapsed_ms": 0,
              "checked_steps": [1],
              "checked_ingredients": ["flour"],
              "notes": "",
              "created_at": "2026-12-22T08:00:00Z",
              "updated_at": "2026-12-22T08:00:00Z"
            }
            """.trimIndent()
        }

        val server = InProcessHttpServer { method, path, body ->
            synchronized(capturedRequests) {
                capturedRequests += Triple(method, path, body)
            }
            if (path == "/health" && method == "GET") {
                return@InProcessHttpServer 200 to """{"status":"ok","schema_version":2}"""
            }
            if (failNextWith400) {
                failNextWith400 = false
                return@InProcessHttpServer 400 to """{"error":"weight_grams must be positive"}"""
            }
            when {
                method == "PUT" && path.startsWith("/api/v1/bakes/") -> {
                    val uuid = path.removePrefix("/api/v1/bakes/")
                    201 to storedRecordJson(uuid, "Probe Loaf", "bulk_fermentation")
                }
                method == "POST" && path == "/api/v1/bakes/sync" -> {
                    200 to """{"bakes":[${storedRecordJson("uuid-sync-1", "Sync Loaf", "cooling")}],"synced_count":1}"""
                }
                method == "GET" && path == "/api/v1/bakes" -> {
                    200 to """{"bakes":[${storedRecordJson("uuid-sync-1", "Sync Loaf", "cooling")}],"count":1}"""
                }
                else -> 404 to """{"error":"Not found"}"""
            }
        }

        server.start()
        val baseUrlNoScheme = "127.0.0.1:${server.port}"
        val repo = BakeSyncRepository(ioDispatcher = Dispatchers.IO, connectTimeoutMs = 2_000, readTimeoutMs = 2_000)

        try {
            // 1. checkHealth (verifies normalizeBaseUrl adds http://)
            val healthRes = repo.checkHealth(baseUrlNoScheme)
            assertTrue(healthRes is BakeSyncResult.Success)
            val health = (healthRes as BakeSyncResult.Success)
            assertEquals(200, health.httpStatus)
            assertEquals("ok", health.data.status)
            assertEquals(2, health.data.schemaVersion)

            // 2. upsertBake (PUT /api/v1/bakes/{uuid})
            val payload = BakeSyncFormatter.buildBakeRecord(
                BakeSession(
                    id = "bake-1",
                    name = "Probe Loaf",
                    bakeStage = BakeStage.BULK_FERMENTATION,
                    status = TimerStatus.RUNNING,
                    startTimestamp = 1_700_000_000_000L,
                    checkedIds = setOf(1),
                    checkedIngredients = setOf("flour"),
                    serverUuid = "uuid-put-1"
                ),
                AppLanguage.EN
            )
            val upsertRes = repo.upsertBake(baseUrlNoScheme, payload)
            assertTrue(upsertRes is BakeSyncResult.Success)
            val upserted = (upsertRes as BakeSyncResult.Success)
            assertEquals(201, upserted.httpStatus)
            assertEquals("uuid-put-1", upserted.data.bakeUuid)
            assertEquals("bulk_fermentation", upserted.data.bakeStage)

            // 3. syncBakes (POST /api/v1/bakes/sync)
            val syncRes = repo.syncBakes(baseUrlNoScheme, listOf(payload.copy(bakeUuid = "uuid-sync-1")))
            assertTrue(syncRes is BakeSyncResult.Success)
            val synced = (syncRes as BakeSyncResult.Success)
            assertEquals(1, synced.data.syncedCount)
            assertEquals("cooling", synced.data.bakes.first().bakeStage)

            // 4. listBakes (GET /api/v1/bakes)
            val listRes = repo.listBakes(baseUrlNoScheme)
            assertTrue(listRes is BakeSyncResult.Success)
            val listed = (listRes as BakeSyncResult.Success)
            assertEquals(1, listed.data.size)
            assertEquals("Sync Loaf", listed.data.first().breadCooked)

            // Verify HTTP methods/paths observed by server
            assertEquals("GET" to "/health", capturedRequests[0].first to capturedRequests[0].second)
            assertEquals("PUT" to "/api/v1/bakes/uuid-put-1", capturedRequests[1].first to capturedRequests[1].second)
            assertTrue(capturedRequests[1].third.contains("\"bread_cooked\":\"Probe Loaf\""))
            assertEquals("POST" to "/api/v1/bakes/sync", capturedRequests[2].first to capturedRequests[2].second)
            assertEquals("GET" to "/api/v1/bakes", capturedRequests[3].first to capturedRequests[3].second)

            // 5. HTTP 400 error handling
            failNextWith400 = true
            val badRes = repo.upsertBake(baseUrlNoScheme, payload)
            assertTrue(badRes is BakeSyncResult.Failure)
            val badFailure = badRes as BakeSyncResult.Failure
            assertEquals(400, badFailure.httpStatus)
            assertFalse(badFailure.isOffline)
            assertEquals("weight_grams must be positive", badFailure.message)
        } finally {
            server.stop()
        }

        // 6. Offline / unreachable port returns isOffline = true
        val freePort = ServerSocket(0).use { it.localPort }
        val offlineRes = repo.checkHealth("http://127.0.0.1:$freePort")
        assertTrue(offlineRes is BakeSyncResult.Failure)
        val offlineFailure = offlineRes as BakeSyncResult.Failure
        assertTrue(offlineFailure.isOffline)
        assertNull(offlineFailure.httpStatus)
        assertNotNull(offlineFailure.message)
    }

    private class InProcessHttpServer(
        private val handler: (method: String, path: String, body: String) -> Pair<Int, String>
    ) {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(false)
        private val executor = Executors.newCachedThreadPool()

        val port: Int get() = socket.localPort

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
                    if (colonIdx > 0) {
                        val name = headerLine.substring(0, colonIdx).trim()
                        val value = headerLine.substring(colonIdx + 1).trim()
                        if (name.equals("Content-Length", ignoreCase = true)) {
                            contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                }

                val body = if (contentLength > 0) {
                    val buf = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(buf, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                    String(buf, 0, read, Charsets.UTF_8)
                } else {
                    ""
                }

                val (status, jsonBody) = handler(method, path, body)
                val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
                val reason = when (status) {
                    200 -> "OK"
                    201 -> "Created"
                    400 -> "Bad Request"
                    404 -> "Not Found"
                    else -> "Error"
                }
                val header = "HTTP/1.1 $status $reason\r\n" +
                    "Content-Type: application/json; charset=utf-8\r\n" +
                    "Content-Length: ${bodyBytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                val out = conn.getOutputStream()
                out.write(header.toByteArray(Charsets.US_ASCII))
                out.write(bodyBytes)
                out.flush()
            }
        }

        private fun readLineCrLf(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) {
                    return if (sb.isEmpty()) null else sb.toString()
                }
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
