package com.sourdough.timer

import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeSessionCodec
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
