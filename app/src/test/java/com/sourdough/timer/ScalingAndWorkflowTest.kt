package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.isTargetValidForState
import com.sourdough.timer.data.resolveAlarmTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScalingAndWorkflowTest {

    @Test
    fun linearIngredientsScaleForArbitraryFlourAmountsAndExactSum() {
        val ing500 = ScalingCalculator.ingredients(500, 1)
        assertEquals(500, ing500.flourGrams)
        assertEquals(230, ing500.whiteWheatGrams)
        assertEquals(230, ing500.wholemealGrams)
        assertEquals(40, ing500.ryeGrams)
        assertEquals(350, ing500.waterMinGrams)
        assertEquals(370, ing500.waterMaxGrams)
        assertEquals(11, ing500.saltGrams)
        assertEquals(100, ing500.activeStarterGrams)
        assertEquals(971, ing500.totalDoughWeightGrams)
        assertEquals(971, ing500.singleLoafDoughWeightGrams)

        val ing600 = ScalingCalculator.ingredients(600, 1)
        assertEquals(600, ing600.flourGrams)
        assertEquals(276, ing600.whiteWheatGrams)
        assertEquals(276, ing600.wholemealGrams)
        assertEquals(48, ing600.ryeGrams)
        assertEquals(420, ing600.waterMinGrams)
        assertEquals(444, ing600.waterMaxGrams)
        assertEquals(13, ing600.saltGrams)
        assertEquals(120, ing600.activeStarterGrams)
        assertEquals(1165, ing600.totalDoughWeightGrams)

        val ing1500 = ScalingCalculator.ingredients(1500, 3)
        assertEquals(1500, ing1500.flourGrams)
        assertEquals(690, ing1500.whiteWheatGrams)
        assertEquals(690, ing1500.wholemealGrams)
        assertEquals(120, ing1500.ryeGrams)
        assertEquals(1050, ing1500.waterMinGrams)
        assertEquals(1110, ing1500.waterMaxGrams)
        assertEquals(33, ing1500.saltGrams)
        assertEquals(300, ing1500.activeStarterGrams)
        assertEquals(2913, ing1500.totalDoughWeightGrams)
        assertEquals(971, ing1500.singleLoafDoughWeightGrams)

        // Odd flour weights must still sum exactly to flourGrams
        for (flour in listOf(100, 333, 555, 777, 1234, 10000)) {
            val ing = ScalingCalculator.ingredients(flour, 1)
            assertEquals(
                flour,
                ing.whiteWheatGrams + ing.wholemealGrams + ing.ryeGrams
            )
        }

        // Clamping bounds
        assertEquals(100, ScalingCalculator.clampFlourGrams(10))
        assertEquals(10000, ScalingCalculator.clampFlourGrams(50000))
        assertEquals(1, ScalingCalculator.clampLoafCount(0))
        assertEquals(20, ScalingCalculator.clampLoafCount(99))
    }

    @Test
    fun loafCountVsSingleLoafWeightTunesTimersAndTemperatures() {
        val base500 = ScalingCalculator.timings(500, 1)
        val batch1000For2 = ScalingCalculator.timings(1000, 2)
        val batch1500For3 = ScalingCalculator.timings(1500, 3)

        // 500g/1, 1000g/2, 1500g/3 all have 500g flour per loaf -> 1.0x baseline timings
        for (tm in listOf(base500, batch1000For2, batch1500For3)) {
            assertEquals(1.0, tm.loafWeightRatio, 1e-6)
            assertEquals(300, tm.bulkMinutes)
            assertEquals(20, tm.firstShapingMinutes)
            assertEquals(20, tm.closedOvenMinutes)
            assertEquals(260, tm.closedOvenTempC)
            assertEquals(20, tm.openOvenMinutes)
            assertEquals(240, tm.openOvenTempC)
            assertEquals(10, tm.upsideDownMinutes)
            assertEquals(230, tm.upsideDownTempC)
        }

        // 1000g single giant loaf -> 2.0x loafWeightRatio -> longer bake & lower temps
        val giant1000 = ScalingCalculator.timings(1000, 1)
        assertEquals(2.0, giant1000.loafWeightRatio, 1e-6)
        assertEquals(320, giant1000.bulkMinutes)
        assertEquals(24, giant1000.firstShapingMinutes)
        assertEquals(28, giant1000.closedOvenMinutes)
        assertEquals(250, giant1000.closedOvenTempC)
        assertEquals(30, giant1000.openOvenMinutes)
        assertEquals(230, giant1000.openOvenTempC)
        assertEquals(14, giant1000.upsideDownMinutes)
        assertEquals(220, giant1000.upsideDownTempC)

        // 600g single loaf -> 1.2x loafWeightRatio
        val single600 = ScalingCalculator.timings(600, 1)
        assertEquals(1.2, single600.loafWeightRatio, 1e-6)
        assertEquals(304, single600.bulkMinutes)
        assertEquals(21, single600.firstShapingMinutes)
        assertEquals(22, single600.closedOvenMinutes)
        assertEquals(260, single600.closedOvenTempC)
        assertEquals(22, single600.openOvenMinutes)
        assertEquals(240, single600.openOvenTempC)
        assertEquals(11, single600.upsideDownMinutes)
        assertEquals(230, single600.upsideDownTempC)

        // Scaled bulk steps preserve baseline at 1.0x and scale end duration at 1.2x / 2.0x
        val baseSteps = ScalingCalculator.scaledBulkSteps(1000, 2)
        assertEquals(FERMENTATION_STEPS.map { it.minutes }, baseSteps.map { it.minutes })
        val giantSteps = ScalingCalculator.scaledBulkSteps(1000, 1)
        assertEquals(320, giantSteps.last().minutes)
        assertEquals("+5h20", giantSteps.last().offsetLabel)
    }

    @Test
    fun scaledRecipeStepsIncludeTwoStepShapingChronometerAndThreePhaseBake() {
        val stepsEn = ScalingCalculator.scaledRecipeSteps(1500, 3, AppLanguage.EN)
        assertEquals(8, stepsEn.size)
        val step5 = stepsEn.first { it.num == 5 }
        val step6 = stepsEn.first { it.num == 6 }
        val step7 = stepsEn.first { it.num == 7 }

        assertTrue(step5.bodyEn.contains("20 minutes"))
        assertTrue(step5.bodyEn.contains("banneton"))
        assertTrue(step5.bodyEn.contains("3 pieces"))
        assertTrue(step6.bodyEn.contains("chronometer"))
        assertTrue(step6.bodyEn.contains("8h to 24h"))
        assertTrue(step7.bodyEn.contains("20 min covered"))
        assertTrue(step7.bodyEn.contains("20 min uncovered"))
        assertTrue(step7.bodyEn.contains("10 min upside down"))
        assertTrue(step7.bodyEn.contains("3 loaves"))

        val stepsFr = ScalingCalculator.scaledRecipeSteps(600, 1, AppLanguage.FR)
        assertTrue(stepsFr.first { it.num == 5 }.bodyFr.contains("21 minutes"))
        assertTrue(stepsFr.first { it.num == 7 }.bodyFr.contains("22 min cocotte fermée"))
    }

    @Test
    fun legacyScaleMigratesWhenFlourGramsAbsent() {
        assertEquals(500 to 1, SourdoughDataStore.resolveFlourAndLoaves(null, 1, null))
        assertEquals(1000 to 2, SourdoughDataStore.resolveFlourAndLoaves(null, 2, null))
        assertEquals(600 to 1, SourdoughDataStore.resolveFlourAndLoaves(600, 2, 1))
        assertEquals(500 to 1, SourdoughDataStore.resolveFlourAndLoaves(null, null, null))
    }

    @Test
    fun coldProofChronometerAndTotalPrepAccumulationWorkAcrossStages() {
        val t0 = 1_700_000_000_000L

        // 1. Bulk fermentation running (500g / 1 loaf -> 300m)
        val bulkState = SourdoughState(
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BULK_FERMENTATION,
            status = TimerStatus.RUNNING,
            startTimestamp = t0
        )
        assertTrue(bulkState.isScalingLocked())
        val tAfterBulk = t0 + TOTAL_MS
        assertEquals(TOTAL_MS, bulkState.totalBakePrepMs(tAfterBulk))

        // 2. First shaping (20m)
        val shape1State = SourdoughState(
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.FIRST_SHAPING,
            status = TimerStatus.RUNNING,
            startTimestamp = tAfterBulk,
            accumulatedPrepMs = TOTAL_MS
        )
        val tAfterShape1 = tAfterBulk + 20 * 60_000L
        assertEquals(TOTAL_MS + 20 * 60_000L, shape1State.totalBakePrepMs(tAfterShape1))

        // 3. Merged Banneton & Fridge (IDLE before putting in fridge -> no active timer elapsed)
        val shape2Accum = TOTAL_MS + 20 * 60_000L
        val shape2State = SourdoughState(
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = null,
            status = TimerStatus.IDLE,
            accumulatedPrepMs = shape2Accum
        )
        assertTrue(shape2State.isScalingLocked())
        assertEquals(shape2Accum, shape2State.totalBakePrepMs(tAfterShape1 + 5 * 60_000L))
        assertEquals(BakeStage.COLD_PROOF, BakeStage.fromCode("second_shaping"))

        // 4. Cold proof chronometer counting UP for 12h
        val fridgeStart = tAfterShape1 + 5 * 60_000L
        val fridgeState = SourdoughState(
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = fridgeStart,
            status = TimerStatus.RUNNING,
            startTimestamp = fridgeStart,
            accumulatedPrepMs = shape2Accum
        )
        val twelveHoursMs = 12 * 3_600_000L
        assertEquals(twelveHoursMs, fridgeState.fridgeElapsedMs(fridgeStart + twelveHoursMs))
        assertEquals(twelveHoursMs, fridgeState.currentStageElapsedMs(fridgeStart + twelveHoursMs))
        assertEquals(shape2Accum + twelveHoursMs, fridgeState.totalBakePrepMs(fridgeStart + twelveHoursMs))

        // 5. Baking phases (20m closed + 20m open + 10m upside down) & Completed
        assertEquals(OvenPhase.OPEN, OvenPhase.CLOSED.nextPhase())
        assertEquals(OvenPhase.UPSIDE_DOWN, OvenPhase.OPEN.nextPhase())
        assertNull(OvenPhase.UPSIDE_DOWN.nextPhase())

        val bakingClosed = SourdoughState(
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            status = TimerStatus.RUNNING,
            startTimestamp = fridgeStart + twelveHoursMs,
            accumulatedPrepMs = shape2Accum + twelveHoursMs
        )
        val tMidClosed = fridgeStart + twelveHoursMs + 10 * 60_000L
        assertEquals(
            shape2Accum + twelveHoursMs + 10 * 60_000L,
            bakingClosed.totalBakePrepMs(tMidClosed)
        )

        val finalAccum = shape2Accum + twelveHoursMs + 50 * 60_000L
        val completed = SourdoughState(
            bakeStage = BakeStage.COMPLETED,
            status = TimerStatus.FINISHED,
            accumulatedPrepMs = finalAccum
        )
        assertEquals(finalAccum, completed.totalBakePrepMs(tMidClosed + 99_999_999L))
    }

    @Test
    fun bakeAlarmTargetsResolveCorrectlyAcrossStages() {
        val state600 = SourdoughState(
            flourGrams = 600,
            loafCount = 1,
            bakeStage = BakeStage.BULK_FERMENTATION
        )
        val bulk1 = resolveAlarmTarget(1, state600) as? BakeAlarmTarget.BulkStepTarget
        val bulkFinal = resolveAlarmTarget(7, state600) as? BakeAlarmTarget.BulkStepTarget
        assertNotNull(bulk1)
        assertNotNull(bulkFinal)
        assertEquals(9001, bulk1!!.requestCode)
        assertFalse(bulk1.isFinalInStage)
        assertEquals(9007, bulkFinal!!.requestCode)
        assertTrue(bulkFinal.isFinalInStage)
        assertEquals(304, bulkFinal.step.minutes)
        assertTrue(isTargetValidForState(bulkFinal, state600))

        val shape1State = state600.updateActiveBake { it.copy(bakeStage = BakeStage.FIRST_SHAPING) }
        val shapeTarget = resolveAlarmTarget(11, shape1State) as? BakeAlarmTarget.FirstShapingTarget
        assertNotNull(shapeTarget)
        assertEquals(9011, shapeTarget!!.requestCode)
        assertEquals(21, shapeTarget.durationMinutes)
        assertTrue(shapeTarget.isFinalInStage)
        assertTrue(isTargetValidForState(shapeTarget, shape1State))
        assertFalse(isTargetValidForState(bulkFinal, shape1State))

        val bakingClosedState = state600.updateActiveBake { it.copy(bakeStage = BakeStage.BAKING, ovenPhase = OvenPhase.CLOSED) }
        val closedTarget = resolveAlarmTarget(21, bakingClosedState) as? BakeAlarmTarget.OvenPhaseTarget
        val openTarget = resolveAlarmTarget(22, bakingClosedState) as? BakeAlarmTarget.OvenPhaseTarget
        val upsideTarget = resolveAlarmTarget(23, bakingClosedState) as? BakeAlarmTarget.OvenPhaseTarget
        val overtimeTarget = resolveAlarmTarget(24, bakingClosedState) as? BakeAlarmTarget.OvenOvertimeTarget
        assertNotNull(closedTarget)
        assertNotNull(openTarget)
        assertNotNull(upsideTarget)
        assertNotNull(overtimeTarget)
        assertEquals(9021, closedTarget!!.requestCode)
        assertEquals(22, closedTarget.durationMinutes)
        assertEquals(260, closedTarget.tempC)
        assertFalse(closedTarget.isFinalInStage)
        // Closed and Open auto-advance continuously into the next oven phase
        assertFalse(closedTarget.stopsTimerOnTrigger)
        assertTrue(isTargetValidForState(closedTarget, bakingClosedState))
        assertTrue(isTargetValidForState(openTarget!!, bakingClosedState))
        assertEquals(9022, openTarget.requestCode)
        assertFalse(openTarget.stopsTimerOnTrigger)
        assertEquals(9023, upsideTarget!!.requestCode)
        assertTrue(upsideTarget.isFinalInStage)
        assertTrue(upsideTarget.stopsTimerOnTrigger)
        assertEquals(9024, overtimeTarget!!.requestCode)
        assertTrue(overtimeTarget.isOvenSafetyAlarm)
        assertTrue(isTargetValidForState(overtimeTarget, bakingClosedState))

        // Continuous total baking duration at 600g/1 loaf: 22m + 22m + 11m = 55m
        assertEquals(55 * 60_000L, activeStageDurationMs(bakingClosedState))

        // Merged Cool + Done stage (BakeStage.COMPLETED) hosts the cooling timer
        val coolingState = state600.updateActiveBake { it.copy(bakeStage = BakeStage.COMPLETED) }
        val coolingTarget = resolveAlarmTarget(31, coolingState) as? BakeAlarmTarget.CoolingTarget
        assertNotNull(coolingTarget)
        assertEquals(9031, coolingTarget!!.requestCode)
        assertEquals(64, coolingTarget.durationMinutes)
        assertTrue(coolingTarget.isFinalInStage)
        assertTrue(isTargetValidForState(coolingTarget, coolingState))
        assertFalse(isTargetValidForState(coolingTarget, bakingClosedState))
        assertEquals(64 * 60_000L, activeStageDurationMs(coolingState))

        assertEquals(0L, activeStageDurationMs(state600.updateActiveBake { it.copy(bakeStage = BakeStage.COLD_PROOF) }))
        assertNull(resolveAlarmTarget(99, state600))
    }

    @Test
    fun stageSerializationRoundTrips() {
        for (stage in BakeStage.entries) {
            assertEquals(stage, BakeStage.fromCode(stage.code))
        }
        for (phase in OvenPhase.entries) {
            assertEquals(phase, OvenPhase.fromCode(phase.code))
        }
    }

    @Test
    fun ovenBakingAutoAdvancesContinuouslyAndTracksOvertime() {
        val start = 1_700_000_000_000L
        val timings = ScalingCalculator.timings(500, 1)
        assertEquals(50 * 60_000L, timings.totalBakingDurationMs)
        assertEquals(0L, timings.ovenPhaseStartOffsetMs(OvenPhase.CLOSED))
        assertEquals(20 * 60_000L, timings.ovenPhaseStartOffsetMs(OvenPhase.OPEN))
        assertEquals(40 * 60_000L, timings.ovenPhaseStartOffsetMs(OvenPhase.UPSIDE_DOWN))

        val running = SourdoughState(
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            status = TimerStatus.RUNNING,
            startTimestamp = start
        )
        assertEquals(OvenPhase.CLOSED, running.currentOvenPhase(start + 19 * 60_000L))
        assertEquals(OvenPhase.OPEN, running.currentOvenPhase(start + 20 * 60_000L))
        assertEquals(OvenPhase.OPEN, running.currentOvenPhase(start + 39 * 60_000L))
        assertEquals(OvenPhase.UPSIDE_DOWN, running.currentOvenPhase(start + 40 * 60_000L))
        assertEquals(0L, running.ovenOvertimeMs(start + 45 * 60_000L))

        val finished = running.updateActiveBake {
            it.copy(
                ovenPhase = OvenPhase.UPSIDE_DOWN,
                status = TimerStatus.FINISHED,
                pausedElapsedMs = timings.totalBakingDurationMs
            )
        }
        assertEquals(0L, finished.ovenOvertimeMs(start + 50 * 60_000L))
        assertEquals(3 * 60_000L, finished.ovenOvertimeMs(start + 53 * 60_000L))
    }
}
