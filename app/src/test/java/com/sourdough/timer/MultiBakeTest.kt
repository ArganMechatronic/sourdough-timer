package com.sourdough.timer

import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AuthUserProfile
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeExtrasCodec
import com.sourdough.timer.data.BakeIngredientPayload
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeSessionCodec
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.FamilyInfo
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.HourlyTempForecast
import com.sourdough.timer.data.IngredientSkus
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.PersistedBakeRecord
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TempSample
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.ui.BakeSessionTransitions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MultiBakeTest {

    @Test
    fun concurrentBakesOperateIndependentlyInFridgePrepAndOven() {
        val t0 = 1_700_000_000_000L
        val fridgeBake = BakeSession(
            id = "bake-1",
            slot = 0,
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = t0 - 10 * 3_600_000L,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 10 * 3_600_000L
        )
        val prepBake = BakeSession(
            id = "bake-2",
            slot = 1,
            flourGrams = 600,
            loafCount = 1,
            bakeStage = BakeStage.PREPARATION,
            checkedIngredients = setOf("flour", "water"),
            status = TimerStatus.IDLE
        )
        val ovenBake = BakeSession(
            id = "bake-3",
            slot = 2,
            flourGrams = 1000,
            loafCount = 2,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 25 * 60_000L
        )

        val state = SourdoughState(
            lang = AppLanguage.EN,
            bakes = listOf(fridgeBake, prepBake, ovenBake),
            activeBakeId = "bake-2"
        )

        assertEquals("bake-2", state.activeBake.id)
        assertEquals(600, state.flourGrams)
        assertFalse(state.isScalingLocked())

        // Resetting active bake (#2) must not disturb fridge (#1) or oven (#3)
        val afterReset = state.afterReset()
        assertEquals(3, afterReset.safeBakes.size)
        assertEquals(BakeStage.COLD_PROOF, afterReset.findBake("bake-1")!!.bakeStage)
        assertEquals(10 * 3_600_000L, afterReset.findBake("bake-1")!!.fridgeElapsedMs(t0))
        assertEquals(BakeStage.BAKING, afterReset.findBake("bake-3")!!.bakeStage)
        assertEquals(OvenPhase.OPEN, afterReset.findBake("bake-3")!!.currentOvenPhase(t0))
        assertTrue(afterReset.findBake("bake-2")!!.checkedIngredients.isEmpty())
    }

    @Test
    fun requestCodesAreUniqueAcrossSlotsAndNeverCollideWithFeedReminder() {
        val seen = mutableSetOf<Int>()
        for (slot in 0 until BakeSession.MAX_CONCURRENT_BAKES) {
            for (targetId in BakeAlarmTarget.ALL_ALARM_TARGET_IDS) {
                val rc = BakeSession.requestCodeFor(slot, targetId)
                assertNotEquals(AlarmScheduler.FEED_REMINDER_REQUEST_CODE, rc)
                assertTrue("Duplicate requestCode $rc for slot=$slot targetId=$targetId", seen.add(rc))
            }
        }
    }

    @Test
    fun bakeSessionCodecAndDataStoreRoundTripMultipleBakes() {
        val t0 = 1_700_000_000_000L
        val bakes = listOf(
            BakeSession(
                id = "bake-1",
                slot = 0,
                name = "Country, Rye % Loaf",
                createdAtMs = t0,
                flourGrams = 600,
                loafCount = 1,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = t0 + 1000L,
                accumulatedPrepMs = 18_000_000L,
                checkedIngredients = setOf("flour", "salt"),
                status = TimerStatus.RUNNING,
                startTimestamp = t0 + 1000L
            ),
            BakeSession(
                id = "bake-2",
                slot = 1,
                name = "",
                createdAtMs = t0 + 5000L,
                flourGrams = 1500,
                loafCount = 3,
                bakeStage = BakeStage.BAKING,
                ovenPhase = OvenPhase.OPEN,
                accumulatedPrepMs = 50_000_000L,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 + 6000L,
                checkedIds = setOf(21),
                triggeredIds = setOf(21),
                activeAlertId = 21
            )
        )

        val encoded = BakeSessionCodec.encode(bakes)
        val decoded = BakeSessionCodec.decode(encoded)
        assertEquals(bakes, decoded)

        val restored = SourdoughDataStore.mapValuesToState(
            langCode = "en",
            bakesEncoded = encoded,
            activeBakeId = "bake-2"
        )
        assertEquals(2, restored.safeBakes.size)
        assertEquals("bake-2", restored.activeBake.id)
        assertEquals(1500, restored.flourGrams)
        assertEquals(3, restored.loafCount)
        assertEquals(BakeStage.BAKING, restored.bakeStage)
        assertEquals("Country, Rye % Loaf", restored.findBake("bake-1")!!.name)
    }

    @Test
    fun ongoingNotificationPrioritizesMostUrgentConcurrentBake() {
        val t0 = 1_700_000_000_000L
        val fridgeBake = BakeSession(
            id = "bake-1",
            slot = 0,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = t0 - 6 * 3_600_000L,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 6 * 3_600_000L
        )
        val ovenBake = BakeSession(
            id = "bake-2",
            slot = 1,
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 10 * 60_000L
        )
        val prepBake = BakeSession(
            id = "bake-3",
            slot = 2,
            bakeStage = BakeStage.PREPARATION,
            status = TimerStatus.IDLE
        )

        // Even while viewing prepBake, the ongoing media bar highlights ovenBake (+1 active for fridgeBake)
        val state = SourdoughState(
            lang = AppLanguage.EN,
            bakes = listOf(fridgeBake, ovenBake, prepBake),
            activeBakeId = "bake-3"
        )
        val summary = buildOngoingBakeSummary(state, t0)
        assertTrue(summary.isActive)
        assertTrue(summary.isRunning)
        assertEquals("bake-2", summary.bakeId)
        assertTrue(summary.title.contains("Bake #2"))
        assertTrue(summary.title.contains("+1 active"))
        assertTrue(summary.subtitle.contains("260°C"))
        // Running oven timer disarms one-tap lock-screen pause to prevent accidental pausing
        assertFalse(summary.allowNotificationPause)

        // Slot allocation reuses lowest free slot when a middle bake is removed
        val nextSlot = BakeSession.allocateNextSlot(listOf(fridgeBake, prepBake))
        assertEquals(1, nextSlot)
    }

    @Test
    fun splitOneLoafFromMultiLoafFridgeKeepsRemainingLoavesTickingWithoutDoubleCountingFlour() {
        val fridgeStart = 1_700_000_000_000L
        val fourLoafBatch = BakeSession(
            id = "batch-4",
            slot = 0,
            name = "Christmas Batch",
            flourGrams = 2000,
            loafCount = 4,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = fridgeStart,
            accumulatedPrepMs = 5 * 3_600_000L,
            status = TimerStatus.RUNNING,
            startTimestamp = fridgeStart,
            serverUuid = "srv-parent",
            flourMix = FlourMixPreset.RYE_WHEAT.toConfig(),
            completedFoldCount = 6,
            ambientTempC = 24.0
        )
        val initial = SourdoughState(
            lang = AppLanguage.EN,
            bakes = listOf(fourLoafBatch),
            activeBakeId = fourLoafBatch.id
        )

        // Day 1 morning (+14h): pull loaf 1 into oven while 3 stay in fridge
        val tLoaf1 = fridgeStart + 14 * 3_600_000L
        val after1 = BakeSessionTransitions.splitOneLoafToBaking(initial, "batch-4", tLoaf1)
        assertNotNull(after1)
        assertEquals(2, after1!!.safeBakes.size)

        val remaining3 = after1.findBake("batch-4")!!
        val loaf1 = after1.activeBake
        assertEquals(BakeStage.COLD_PROOF, remaining3.bakeStage)
        assertEquals(TimerStatus.RUNNING, remaining3.status)
        assertEquals(fridgeStart, remaining3.fridgeStartTimestamp)
        assertEquals(3, remaining3.loafCount)
        assertEquals(1500, remaining3.flourGrams)

        assertEquals(BakeStage.BAKING, loaf1.bakeStage)
        assertEquals(TimerStatus.IDLE, loaf1.status)
        assertEquals(1, loaf1.loafCount)
        assertEquals(500, loaf1.flourGrams)
        assertEquals(14 * 60, loaf1.coldProofActualMinutes)
        assertEquals(6, loaf1.completedFoldCount)
        assertEquals(24.0, loaf1.ambientTempC, 1e-6)
        assertEquals(FlourMixPreset.RYE_WHEAT.id, loaf1.flourMix.presetId)
        assertNotEquals("srv-parent", loaf1.serverUuid)

        // Day 2 morning (+36h): pull loaf 2 into oven while 2 stay in fridge
        val tLoaf2 = fridgeStart + 36 * 3_600_000L
        val after2 = BakeSessionTransitions.splitOneLoafToBaking(after1, "batch-4", tLoaf2)!!
        assertEquals(3, after2.safeBakes.size)
        val remaining2 = after2.findBake("batch-4")!!
        val loaf2 = after2.activeBake
        assertEquals(2, remaining2.loafCount)
        assertEquals(1000, remaining2.flourGrams)
        assertEquals(36 * 60, loaf2.coldProofActualMinutes)
        assertEquals(2000, after2.safeBakes.sumOf { it.flourGrams })

        // Odd flour division (1000g / 3 loaves) preserves exact total flour across splits
        val threeBatch = fourLoafBatch.copy(id = "batch-3", flourGrams = 1000, loafCount = 3)
        val s3 = SourdoughState(bakes = listOf(threeBatch), activeBakeId = "batch-3")
        val s3a = BakeSessionTransitions.splitOneLoafToBaking(s3, "batch-3", tLoaf1)!!
        val s3b = BakeSessionTransitions.splitOneLoafToBaking(s3a, "batch-3", tLoaf2)!!
        assertEquals(1000, s3b.safeBakes.sumOf { it.flourGrams })
        assertEquals(1, s3b.findBake("batch-3")!!.loafCount)
        // Cannot split once down to 1 loaf
        assertNull(BakeSessionTransitions.splitOneLoafToBaking(s3b, "batch-3", tLoaf2))
    }

    @Test
    fun ovenPhaseMinuteAdjustmentWorksIdleAndLiveAndPersistsInBakeExtras() {
        val t0 = 1_700_000_000_000L
        val idleOven = BakeSession(
            id = "oven-1",
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            status = TimerStatus.IDLE
        )
        assertEquals(20, idleOven.currentTimings().closedOvenMinutes)
        assertEquals(20, idleOven.currentTimings().openOvenMinutes)
        assertEquals(10, idleOven.currentTimings().upsideDownMinutes)
        assertEquals(50, idleOven.currentTimings().totalBakingMinutes)

        // Adjust all 3 phases while IDLE
        val adjusted = idleOven
            .let { BakeSessionTransitions.adjustOvenPhaseMinutes(it, OvenPhase.CLOSED, 2, t0) }
            .let { BakeSessionTransitions.adjustOvenPhaseMinutes(it, OvenPhase.OPEN, -1, t0) }
            .let { BakeSessionTransitions.adjustOvenPhaseMinutes(it, OvenPhase.UPSIDE_DOWN, 1, t0) }
        assertEquals(22, adjusted.currentTimings().closedOvenMinutes)
        assertEquals(19, adjusted.currentTimings().openOvenMinutes)
        assertEquals(11, adjusted.currentTimings().upsideDownMinutes)
        assertEquals(52, adjusted.currentTimings().totalBakingMinutes)

        // Round-trip via BakeExtrasCodec
        val encoded = BakeExtrasCodec.encode(listOf(adjusted))
        val hydrated = BakeExtrasCodec.hydrate(listOf(BakeSession(id = "oven-1", bakeStage = BakeStage.BAKING)), encoded).first()
        assertEquals(2, hydrated.ovenClosedDeltaMin)
        assertEquals(-1, hydrated.ovenOpenDeltaMin)
        assertEquals(1, hydrated.ovenUpsideDownDeltaMin)
        assertEquals(52, hydrated.currentTimings().totalBakingMinutes)

        // Live adjustment while RUNNING in OPEN phase: elapsed = 22m + 18m30s (30s left in 19m OPEN)
        val runningOpen = hydrated.copy(
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - (22 * 60_000L + 18 * 60_000L + 30_000L)
        )
        // Cannot shrink OPEN below elapsed+1m (19m)
        val cannotShrink = BakeSessionTransitions.adjustOvenPhaseMinutes(runningOpen, OvenPhase.OPEN, -1, t0)
        assertEquals(19, cannotShrink.currentTimings().openOvenMinutes)
        // Can extend OPEN by +1m to 20m
        val extended = BakeSessionTransitions.adjustOvenPhaseMinutes(runningOpen, OvenPhase.OPEN, 1, t0)
        assertEquals(20, extended.currentTimings().openOvenMinutes)
        assertEquals(53, extended.currentTimings().totalBakingMinutes)
    }

    @Test
    fun restoreActiveBakesFromServerReplacesBlankPlaceholderAndPreservesFridgeChronometerAndMix() {
        val t0 = 1_700_000_000_000L
        val fridgeStart = t0 - 15 * 3_600_000L
        val blankInitial = SourdoughState(lang = AppLanguage.EN)

        val completedLoaf = PersistedBakeRecord(
            id = 3,
            bakeUuid = "uuid-completed-1",
            breadCooked = "First Christmas loaf",
            date = "2026-12-24T18:42:17Z",
            weightGrams = 1165,
            prepTimeMinutes = 1256,
            loafCount = 1,
            createdAt = "2026-12-24T18:42:17Z",
            flourGrams = 600,
            bakeStage = "completed",
            timerStatus = "finished"
        )
        val activeFridgeBatch = PersistedBakeRecord(
            id = 6,
            bakeUuid = "uuid-fridge-3",
            breadCooked = "Christmas Batch",
            date = "2026-12-24T19:03:00Z",
            weightGrams = 3496,
            prepTimeMinutes = 344,
            loafCount = 3,
            createdAt = "2026-12-24T19:03:00Z",
            flourGrams = 1800,
            bakeStage = "cold_proof",
            ovenPhase = "closed",
            timerStatus = "running",
            accumulatedPrepMs = 344 * 60_000L,
            fridgeStartMs = fridgeStart,
            stageStartMs = fridgeStart,
            presetId = "custom",
            hydrationPct = 72.0,
            completedFoldCount = 6,
            autolyseMinutes = 20,
            bulkMinutes = 304,
            ingredients = listOf(
                BakeIngredientPayload(IngredientSkus.FLOUR_WHEAT_WHITE, "flour", "White", 1062.0, 59.0, 59.0),
                BakeIngredientPayload(IngredientSkus.FLOUR_WHEAT_WHOLEMEAL, "flour", "Wholemeal", 738.0, 41.0, 41.0)
            )
        )
        val idlePrepStub = completedLoaf.copy(
            id = 5,
            bakeUuid = "uuid-idle-prep",
            bakeStage = "preparation",
            timerStatus = "idle"
        )

        val (restoredState, count) = BakeSessionTransitions.restoreActiveBakesFromServer(
            state = blankInitial,
            remoteBakes = listOf(completedLoaf, activeFridgeBatch, idlePrepStub),
            nowMs = t0
        )

        assertEquals(1, count)
        assertEquals(1, restoredState.safeBakes.size)
        val restored = restoredState.activeBake
        assertEquals("uuid-fridge-3", restored.serverUuid)
        assertEquals("Christmas Batch", restored.name)
        assertEquals(1800, restored.flourGrams)
        assertEquals(3, restored.loafCount)
        assertEquals(BakeStage.COLD_PROOF, restored.bakeStage)
        assertEquals(TimerStatus.RUNNING, restored.status)
        assertEquals(fridgeStart, restored.fridgeStartTimestamp)
        assertEquals(59, restored.flourMix.whiteWheatPct)
        assertEquals(41, restored.flourMix.wholemealPct)
        assertEquals(0, restored.flourMix.ryePct)
        assertEquals(6, restored.completedFoldCount)

        // Running restore a second time deduplicates by serverUuid (0 added)
        val (secondState, secondCount) = BakeSessionTransitions.restoreActiveBakesFromServer(
            state = restoredState,
            remoteBakes = listOf(completedLoaf, activeFridgeBatch),
            nowMs = t0
        )
        assertEquals(0, secondCount)
        assertEquals(1, secondState.safeBakes.size)
    }

    @Test
    fun mergeRemoteBakeSessionAppliesOnlyNewerVersionsAndPreservesV4Fields() {
        val t0 = 1_700_000_000_000L
        val local = BakeSession(
            id = "bake-fam-1",
            slot = 0,
            name = "Shared Country",
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BULK_FERMENTATION,
            status = TimerStatus.RUNNING,
            startTimestamp = t0,
            checkedIds = setOf(1),
            activeAlertId = 2,
            serverUuid = "fam-uuid-1",
            localPhotoPath = "/tmp/local.jpg",
            version = 3,
            ambientTempC = 22.0
        )

        val staleRemote = PersistedBakeRecord(
            id = 10,
            bakeUuid = "fam-uuid-1",
            breadCooked = "Stale Title",
            date = "2026-12-28T10:00:00Z",
            weightGrams = 971,
            prepTimeMinutes = 60,
            loafCount = 1,
            createdAt = "2026-12-28T10:00:00Z",
            bakeStage = "bulk_fermentation",
            timerStatus = "paused",
            checkedSteps = listOf(1, 2, 3),
            version = 2,
            lastUpdatedByName = "StaleUser"
        )
        // Version <= local.version must be ignored unless forced
        assertEquals(local, BakeSessionTransitions.mergeRemoteBakeSession(local, staleRemote))

        val newerRemote = staleRemote.copy(
            breadCooked = "Shared Country",
            bakeStage = "bulk_fermentation",
            timerStatus = "running",
            stageStartMs = t0,
            checkedSteps = listOf(1, 2),
            version = 4,
            lastUpdatedByName = "Bob",
            ovenClosedDeltaMin = 2,
            ambientTempC = 24.5,
            tempSamples = listOf(TempSample(0L, 22.0), TempSample(3_600_000L, 24.5)),
            forecastPoints = listOf(HourlyTempForecast(t0 + 3_600_000L, 25.0))
        )
        val merged = BakeSessionTransitions.mergeRemoteBakeSession(local, newerRemote)
        assertEquals(4, merged.version)
        assertEquals("Bob", merged.lastUpdatedByName)
        assertEquals(setOf(1, 2), merged.checkedIds)
        // Alert 2 was checked remotely so local activeAlertId clears
        assertNull(merged.activeAlertId)
        assertEquals("/tmp/local.jpg", merged.localPhotoPath)
        assertEquals(2, merged.ovenClosedDeltaMin)
        assertEquals(24.5, merged.ambientTempC, 1e-6)
        assertEquals(2, merged.tempSamples.size)
        assertEquals(1, merged.forecastPoints.size)
    }

    @Test
    fun splitOneLoafSetsParentAndBatchLineageOnBothSourceAndChild() {
        val t0 = 1_700_000_000_000L
        val parent = BakeSession(
            id = "batch-lineage",
            slot = 0,
            name = "Holiday Batch",
            flourGrams = 1000,
            loafCount = 2,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = t0,
            status = TimerStatus.RUNNING,
            startTimestamp = t0,
            serverUuid = "srv-lineage-1"
        )
        val split = BakeSessionTransitions.splitOneLoafToBaking(
            state = SourdoughState(bakes = listOf(parent), activeBakeId = parent.id),
            bakeId = parent.id,
            nowMs = t0 + 10 * 3_600_000L
        )!!
        val updatedParent = split.findBake(parent.id)!!
        val child = split.activeBake
        assertEquals("srv-lineage-1", updatedParent.batchUuid)
        assertEquals("srv-lineage-1", child.parentBakeUuid)
        assertEquals("srv-lineage-1", child.batchUuid)
    }

    @Test
    fun syncSingleBakeAndPhotoPreservesServerVersionAndHandlesPhotoFailure() = runBlocking {
        var nextStatus = 200
        var returnedVersion = 5
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val running = AtomicBoolean(true)
        val serverThread = thread(isDaemon = true) {
            while (running.get() && !server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: Exception) {
                    break
                }
                socket.use { client ->
                    val input = BufferedInputStream(client.getInputStream())
                    val headerBytes = ArrayList<Byte>()
                    var prev3 = 0
                    var prev2 = 0
                    var prev1 = 0
                    while (true) {
                        val b = input.read()
                        if (b == -1) break
                        headerBytes.add(b.toByte())
                        if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                            break
                        }
                        prev3 = prev2
                        prev2 = prev1
                        prev1 = b
                    }
                    val headers = String(headerBytes.toByteArray(), Charsets.ISO_8859_1)
                    val contentLength = Regex("(?im)^Content-Length:\\s*(\\d+)\\s*$")
                        .find(headers)
                        ?.groupValues
                        ?.get(1)
                        ?.toIntOrNull()
                        ?: 0
                    var remaining = contentLength
                    val sink = ByteArray(1024)
                    while (remaining > 0) {
                        val read = input.read(sink, 0, minOf(sink.size, remaining))
                        if (read <= 0) break
                        remaining -= read
                    }

                    val (code, statusText, body) = if (nextStatus == 200) {
                        Triple(
                            200,
                            "OK",
                            """
                                {
                                  "id": 42,
                                  "bake_uuid": "srv-ver-1",
                                  "bread_cooked": "Family Boule",
                                  "date": "2026-12-28",
                                  "created_at": "2026-12-28T12:00:00Z",
                                  "flour_grams": 500,
                                  "weight_grams": 910,
                                  "loaf_count": 1,
                                  "prep_time_minutes": 300,
                                  "bake_stage": "bulk_fermentation",
                                  "version": $returnedVersion
                                }
                            """.trimIndent()
                        )
                    } else {
                        Triple(nextStatus, "Internal Server Error", """{"error":"server failure"}""")
                    }
                    val bodyBytes = body.toByteArray(Charsets.UTF_8)
                    val responseHead = (
                        "HTTP/1.1 $code $statusText\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Content-Length: ${bodyBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    client.getOutputStream().use { out ->
                        out.write(responseHead)
                        out.write(bodyBytes)
                        out.flush()
                    }
                }
            }
        }
        try {
            val baseUrl = "http://127.0.0.1:${server.localPort}"
            val repo = BakeSyncRepository()
            val cleanBake = BakeSession(
                id = "bake-ver",
                slot = 0,
                name = "Family Boule",
                serverUuid = "srv-ver-1",
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.RUNNING,
                version = 1
            )

            val syncedOutcome = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = cleanBake,
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { null },
                missingFileError = "Missing photo"
            )
            assertEquals(BakeSyncStatus.SYNCED, syncedOutcome.syncStatus)
            assertEquals(5, syncedOutcome.syncedVersion)

            returnedVersion = 6
            val photoFailOutcome = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = cleanBake.copy(localPhotoPath = "/nonexistent/photo.jpg", photoSynced = false),
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { null },
                missingFileError = "Missing photo"
            )
            assertEquals(BakeSyncStatus.FAILED, photoFailOutcome.syncStatus)
            assertEquals("Missing photo", photoFailOutcome.lastSyncError)
            assertEquals(6, photoFailOutcome.syncedVersion)

            nextStatus = 500
            val upsertFailOutcome = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = cleanBake,
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { null },
                missingFileError = "Missing photo"
            )
            assertEquals(BakeSyncStatus.FAILED, upsertFailOutcome.syncStatus)
            assertNull(upsertFailOutcome.syncedVersion)
        } finally {
            running.set(false)
            runCatching { server.close() }
            serverThread.join(1_000L)
        }
    }

    @Test
    fun shouldPollFamilyBakesEnablesPassiveFamilyObserversWithIdleLocalBake() {
        val idleGuest = SourdoughState(
            bakes = listOf(
                BakeSession(
                    id = "idle-prep",
                    slot = 0,
                    bakeStage = BakeStage.PREPARATION,
                    status = TimerStatus.IDLE,
                    shareWithFamily = false
                )
            )
        )
        assertFalse(BakeSessionTransitions.shouldPollFamilyBakes(idleGuest))

        val signedInUser = AuthUserProfile(
            userUuid = "user-1",
            email = "baker@example.com",
            displayName = "Baker",
            familyId = 7,
            familyName = "Corvisy Kitchen"
        )
        val noFamilyState = idleGuest.copy(
            authToken = "tok-123",
            authUser = signedInUser.copy(familyId = null, familyName = null),
            familyState = null
        )
        assertFalse(BakeSessionTransitions.shouldPollFamilyBakes(noFamilyState))

        val passiveObserverState = noFamilyState.copy(
            authUser = signedInUser,
            familyState = FamilyInfo(
                id = 7,
                familyUuid = "fam-uuid-7",
                name = "Corvisy Kitchen",
                inviteCode = "SOUR-1234"
            )
        )
        assertTrue(BakeSessionTransitions.shouldPollFamilyBakes(passiveObserverState))
    }
}
