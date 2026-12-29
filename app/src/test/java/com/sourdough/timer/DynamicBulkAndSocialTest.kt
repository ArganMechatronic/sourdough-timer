package com.sourdough.timer

import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AmbientTemperatureRepository
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AuthUserProfile
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeExtrasCodec
import com.sourdough.timer.data.BakeJsonCodec
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeSessionCodec
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.BakeWorkflowTransitions
import com.sourdough.timer.data.FINAL_BULK_STEP_ID
import com.sourdough.timer.data.FamilyBakeActionRequest
import com.sourdough.timer.data.FamilyInfo
import com.sourdough.timer.data.FamilyMember
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.HourlyTempForecast
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TempSample
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.CrumbV4Strings
import com.sourdough.timer.i18n.Strings
import kotlinx.coroutines.Dispatchers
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
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class DynamicBulkAndSocialTest {

    @Test
    fun dynamicBulkProjectionMatchesStaticTimingsWithoutDoubleCountingMixFactor() {
        val now = 1_700_000_000_000L
        for (mix in listOf(
            FlourMixPreset.CLASSIC_COUNTRY.toConfig(),
            FlourMixPreset.TARTINE_COUNTRY.toConfig(),
            FlourMixPreset.RYE_WHEAT.toConfig(),
            FlourMixPreset.SEEDED_MULTIGRAIN.toConfig()
        )) {
            for (temp in listOf(18.0, 22.0, 26.0)) {
                val staticTimings = ScalingCalculator.timings(
                    flourGrams = 1000,
                    loafCount = 2,
                    ambientTempC = temp,
                    flourMix = mix
                )
                val projected = ScalingCalculator.projectDynamicBulk(
                    flourGrams = 1000,
                    loafCount = 2,
                    currentTempC = temp,
                    flourMix = mix,
                    tempSamples = emptyList(),
                    forecastPoints = emptyList(),
                    elapsedMs = 0L,
                    nowMs = now
                )
                assertEquals(
                    "Mismatch for ${mix.presetId} at ${temp}C",
                    staticTimings.bulkMinutes,
                    projected.totalBulkMinutes
                )
                assertEquals(7, projected.steps.size)
                assertEquals(staticTimings.bulkMinutes, projected.steps.last().minutes)
            }
        }
    }

    @Test
    fun dynamicBulkProjectionIsPauseResumeSafeAndAdaptsAcrossTempChangesAndForecasts() {
        val t0 = 1_700_000_000_000L
        val elapsedAtFold2 = 86 * 60_000L
        val samples = listOf(
            TempSample(0L, 22.0),
            TempSample(elapsedAtFold2, 26.0)
        )

        // Pause for 3 hours does not alter stage-elapsed projection
        val projAtResume = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 26.0,
            flourMix = FlourMixConfig.DEFAULT,
            tempSamples = samples,
            forecastPoints = emptyList(),
            elapsedMs = elapsedAtFold2,
            nowMs = t0 + elapsedAtFold2 + 3 * 3_600_000L,
            checkedIds = setOf(1, 2)
        )
        val projImmediate = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 26.0,
            flourMix = FlourMixConfig.DEFAULT,
            tempSamples = samples,
            forecastPoints = emptyList(),
            elapsedMs = elapsedAtFold2,
            nowMs = t0 + elapsedAtFold2,
            checkedIds = setOf(1, 2)
        )
        assertEquals(projImmediate.totalBulkMinutes, projAtResume.totalBulkMinutes)
        assertEquals(projImmediate.steps.map { it.minutes }, projAtResume.steps.map { it.minutes })

        // Checked folds 1 & 2 preserve 43m & 86m; remaining steps shorten from 300m to ~240m
        assertEquals(43, projImmediate.steps[0].minutes)
        assertEquals(86, projImmediate.steps[1].minutes)
        assertTrue(
            "Expected shortened dynamic bulk < 260m, got ${projImmediate.totalBulkMinutes}",
            projImmediate.totalBulkMinutes in 230..255
        )
        for (i in 1 until projImmediate.steps.size) {
            assertTrue(projImmediate.steps[i].minutes > projImmediate.steps[i - 1].minutes)
        }

        // Forecast warming from 20C -> 26C -> 28C shortens vs constant 20C
        val baselineCool = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 20.0,
            elapsedMs = 0L,
            nowMs = t0
        )
        val warmingForecast = listOf(
            HourlyTempForecast(t0 + 1 * 3_600_000L, 25.0),
            HourlyTempForecast(t0 + 2 * 3_600_000L, 27.0),
            HourlyTempForecast(t0 + 3 * 3_600_000L, 28.0)
        )
        val withWarming = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 20.0,
            forecastPoints = warmingForecast,
            elapsedMs = 0L,
            nowMs = t0
        )
        assertTrue(
            "Warming forecast (${withWarming.totalBulkMinutes}m) should be faster than constant 20C (${baselineCool.totalBulkMinutes}m)",
            withWarming.totalBulkMinutes < baselineCool.totalBulkMinutes
        )

        // Cooling forecast lengthens vs constant 26C
        val baselineWarm = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 26.0,
            elapsedMs = 0L,
            nowMs = t0
        )
        val coolingForecast = listOf(
            HourlyTempForecast(t0 + 1 * 3_600_000L, 18.0),
            HourlyTempForecast(t0 + 2 * 3_600_000L, 17.0)
        )
        val withCooling = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 26.0,
            forecastPoints = coolingForecast,
            elapsedMs = 0L,
            nowMs = t0
        )
        assertTrue(
            "Cooling forecast (${withCooling.totalBulkMinutes}m) should be slower than constant 26C (${baselineWarm.totalBulkMinutes}m)",
            withCooling.totalBulkMinutes > baselineWarm.totalBulkMinutes
        )
    }

    @Test
    fun dynamicBulkTemperatureSpikeClampsRemainingStepsMonotonicallyWithoutCrashing() {
        val t0 = 1_700_000_000_000L
        // 200 minutes elapsed at 22C, only 2 minutes remaining after sudden 32C spike with 6 unchecked folds
        val spike = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 32.0,
            tempSamples = listOf(
                TempSample(0L, 25.0),
                TempSample(200 * 60_000L, 32.0)
            ),
            elapsedMs = 200 * 60_000L,
            nowMs = t0 + 200 * 60_000L,
            checkedIds = emptySet()
        )
        assertEquals(7, spike.steps.size)
        assertEquals(spike.totalBulkMinutes, spike.steps.last { it.id == FINAL_BULK_STEP_ID }.minutes)
        for (i in 1 until spike.steps.size) {
            assertTrue(
                "Step ${spike.steps[i].id} (${spike.steps[i].minutes}) must be >= step ${spike.steps[i - 1].id} (${spike.steps[i - 1].minutes})",
                spike.steps[i].minutes >= spike.steps[i - 1].minutes
            )
        }

        // Now-aware BakeSession + ongoing summary propagate dynamic bulk duration
        val bake = BakeSession(
            id = "dyn-1",
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BULK_FERMENTATION,
            status = TimerStatus.RUNNING,
            startTimestamp = t0,
            ambientTempC = 26.0,
            checkedIds = setOf(1, 2),
            tempSamples = listOf(TempSample(0L, 22.0), TempSample(86 * 60_000L, 26.0))
        )
        val dynNow = t0 + 86 * 60_000L
        val dynTimings = bake.currentTimings(dynNow)
        val dynSteps = bake.scaledBulkSteps(dynNow)
        assertEquals(dynTimings.bulkMinutes, dynSteps.last().minutes)
        assertTrue(dynTimings.bulkMinutes < 300)

        val summary = buildOngoingBakeSummary(
            SourdoughState(lang = AppLanguage.EN, bakes = listOf(bake), activeBakeId = bake.id),
            dynNow
        )
        assertEquals(dynTimings.bulkDurationMs, summary.totalMs)

        // recordTemperatureChange preserves initial sample at 0L and resolveAlarmTarget uses nowMs
        val recorded = BakeWorkflowTransitions.recordTemperatureChange(
            BakeSession(
                id = "rec-1",
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.RUNNING,
                startTimestamp = t0,
                ambientTempC = 22.0
            ),
            newTempC = 26.0,
            nowMs = t0 + 86 * 60_000L
        )
        assertEquals(2, recorded.tempSamples.size)
        assertEquals(0L, recorded.tempSamples[0].elapsedMs)
        assertEquals(22.0, recorded.tempSamples[0].tempC, 1e-6)
        assertEquals(86 * 60_000L, recorded.tempSamples[1].elapsedMs)
        assertEquals(26.0, recorded.tempSamples[1].tempC, 1e-6)

        val resolvedFinal = resolveAlarmTarget(FINAL_BULK_STEP_ID, recorded, dynNow) as BakeAlarmTarget.BulkStepTarget
        assertEquals(recorded.currentTimings(dynNow).bulkMinutes, resolvedFinal.step.minutes)
        assertEquals(recorded.currentTimings(dynNow).bulkDurationMs, activeStageDurationMs(recorded, dynNow))
    }

    @Test
    fun earlyManualCheckDuringHeatSpikeAndExtremeTempClampingKeepStepsMonotonicAndMatched() {
        val t0 = 1_700_000_000_000L

        // 1. Repro: early manual check on step 6 (checkedIds = {6}) during 14C -> 32C heat spike
        val earlyCheckHeatSpike = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 32.0,
            tempSamples = listOf(
                TempSample(0L, 14.0),
                TempSample(100 * 60_000L, 32.0)
            ),
            elapsedMs = 100 * 60_000L,
            nowMs = t0 + 100 * 60_000L,
            checkedIds = setOf(6),
            priorSteps = null
        )
        assertEquals(7, earlyCheckHeatSpike.steps.size)
        assertEquals(
            earlyCheckHeatSpike.totalBulkMinutes,
            earlyCheckHeatSpike.steps.last { it.id == FINAL_BULK_STEP_ID }.minutes
        )
        for (i in 1 until earlyCheckHeatSpike.steps.size) {
            val prev = earlyCheckHeatSpike.steps[i - 1]
            val curr = earlyCheckHeatSpike.steps[i]
            assertTrue(
                "Step ${curr.id} (${curr.minutes}m) must be >= step ${prev.id} (${prev.minutes}m) and <= total (${earlyCheckHeatSpike.totalBulkMinutes}m)",
                curr.minutes >= prev.minutes && curr.minutes <= earlyCheckHeatSpike.totalBulkMinutes
            )
        }

        // Also verify explicit priorSteps exceeding totalBulkMinutes clamps safely <= totalBulkMinutes
        val coldPrior = ScalingCalculator.scaledBulkSteps(500, 1, 14.0)
        val withColdPrior = ScalingCalculator.projectDynamicBulk(
            flourGrams = 500,
            loafCount = 1,
            currentTempC = 32.0,
            tempSamples = listOf(
                TempSample(0L, 14.0),
                TempSample(100 * 60_000L, 32.0)
            ),
            elapsedMs = 100 * 60_000L,
            nowMs = t0 + 100 * 60_000L,
            checkedIds = setOf(6),
            priorSteps = coldPrior
        )
        for (i in 1 until withColdPrior.steps.size) {
            assertTrue(withColdPrior.steps[i].minutes >= withColdPrior.steps[i - 1].minutes)
            assertTrue(withColdPrior.steps[i].minutes <= withColdPrior.totalBulkMinutes)
        }

        // 2. Extreme temperatures (14C capped at 540m, 32C capped at 150m) match scaledBulkSteps exactly at t=0
        for (extremeTemp in listOf(14.0, 32.0)) {
            val fastPath = ScalingCalculator.scaledBulkSteps(500, 1, extremeTemp)
            val projected = ScalingCalculator.projectDynamicBulk(
                flourGrams = 500,
                loafCount = 1,
                currentTempC = extremeTemp,
                elapsedMs = 0L,
                nowMs = t0
            )
            assertEquals(
                "Step schedule mismatch at ${extremeTemp}C",
                fastPath.map { it.minutes },
                projected.steps.map { it.minutes }
            )
        }
    }

    @Test
    fun openMeteoHourlyForecastParserExtractsCurrentAndKitchenHourlyPoints() {
        val json = """
            {
              "latitude": -37.68,
              "longitude": 176.16,
              "current_units": {"time": "unixtime", "temperature_2m": "°C"},
              "current": {"time": 1735400000, "temperature_2m": 19.5},
              "hourly_units": {"time": "unixtime", "temperature_2m": "°C"},
              "hourly": {
                "time": [1735400000, 1735403600, 1735407200],
                "temperature_2m": [19.5, 25.0, 10.0]
              }
            }
        """.trimIndent()
        val parsed = AmbientTemperatureRepository.parseOpenMeteoWeather(json)
        assertNotNull(parsed)
        assertEquals(19.5, parsed!!.currentTempC, 1e-6)
        assertEquals(3, parsed.hourlyForecast.size)
        assertEquals(1_735_400_000_000L, parsed.hourlyForecast[0].epochMs)
        assertEquals(20.0, parsed.hourlyForecast[0].kitchenTempC, 1e-6)
        assertEquals(1_735_403_600_000L, parsed.hourlyForecast[1].epochMs)
        assertEquals(
            ScalingCalculator.estimateKitchenTempFromOutdoor(25.0),
            parsed.hourlyForecast[1].kitchenTempC,
            1e-6
        )
        assertEquals(
            ScalingCalculator.estimateKitchenTempFromOutdoor(10.0),
            parsed.hourlyForecast[2].kitchenTempC,
            1e-6
        )
    }

    @Test
    fun shapingTheoreticalPerLoafWeightMatchesTotalDoughDividedByLoafCount() {
        val single = ScalingCalculator.ingredients(500, 1, FlourMixPreset.CLASSIC_COUNTRY.toConfig())
        assertEquals(971, single.totalDoughWeightGrams)
        assertEquals(971, single.singleLoafDoughWeightGrams)
        assertEquals(971, ScalingCalculator.singleLoafDoughWeightGrams(500, 1))

        val multi = ScalingCalculator.ingredients(1500, 3, FlourMixPreset.CLASSIC_COUNTRY.toConfig())
        assertEquals(2913, multi.totalDoughWeightGrams)
        assertEquals(971, multi.singleLoafDoughWeightGrams)

        val seeded = ScalingCalculator.ingredients(1000, 2, FlourMixPreset.SEEDED_MULTIGRAIN.toConfig())
        assertEquals(2222, seeded.totalDoughWeightGrams)
        assertEquals(1111, seeded.singleLoafDoughWeightGrams)

        val odd = ScalingCalculator.ingredients(600, 2, FlourMixPreset.CLASSIC_COUNTRY.toConfig())
        assertEquals(583, odd.singleLoafDoughWeightGrams) // 1165 / 2 = 582.5 -> 583
    }

    @Test
    fun afterResetClearsBakeNameAndV4LineageAndSplitLoafSetsParentBatchUuids() {
        val t0 = 1_700_000_000_000L
        val namedCompleted = BakeSession(
            id = "bake-1",
            slot = 0,
            name = "Christmas Loaf",
            createdAtMs = 1_699_000_000_000L,
            flourGrams = 600,
            loafCount = 1,
            bakeStage = BakeStage.COMPLETED,
            status = TimerStatus.FINISHED,
            serverUuid = "old-uuid",
            parentBakeUuid = "parent-uuid",
            batchUuid = "batch-uuid",
            version = 4,
            lastUpdatedByName = "Alice",
            tempSamples = listOf(TempSample(0L, 22.0)),
            forecastPoints = listOf(HourlyTempForecast(t0, 23.0)),
            flourMix = FlourMixPreset.RYE_WHEAT.toConfig(),
            ambientTempC = 23.5
        )
        val reset = namedCompleted.afterReset(t0)
        assertEquals("", reset.name)
        assertEquals(t0, reset.createdAtMs)
        assertNull(reset.parentBakeUuid)
        assertEquals("", reset.batchUuid)
        assertEquals(1, reset.version)
        assertEquals("", reset.lastUpdatedByName)
        assertTrue(reset.tempSamples.isEmpty())
        assertTrue(reset.forecastPoints.isEmpty())
        assertNotEquals("old-uuid", reset.serverUuid)
        // Recipe preferences survive reset
        assertEquals(600, reset.flourGrams)
        assertEquals(FlourMixPreset.RYE_WHEAT.id, reset.flourMix.presetId)
        assertEquals(23.5, reset.ambientTempC, 1e-6)

        // Split loaf with initially blank serverUuid generates parent UUID before assigning batch/parent lineage
        val sourceBlankUuid = BakeSession(
            id = "batch-blank",
            slot = 0,
            name = "Weekend Batch",
            flourGrams = 1500,
            loafCount = 3,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = t0,
            status = TimerStatus.RUNNING,
            startTimestamp = t0,
            serverUuid = "",
            tempSamples = listOf(TempSample(0L, 21.0))
        )
        val splitState = BakeWorkflowTransitions.splitOneLoafToBaking(
            SourdoughState(bakes = listOf(sourceBlankUuid), activeBakeId = sourceBlankUuid.id),
            sourceBlankUuid.id,
            t0 + 12 * 3_600_000L
        )
        assertNotNull(splitState)
        val updatedParent = splitState!!.findBake("batch-blank")!!
        val childLoaf = splitState.activeBake
        assertTrue(updatedParent.serverUuid.isNotBlank())
        assertEquals(updatedParent.serverUuid, updatedParent.batchUuid)
        assertEquals(updatedParent.serverUuid, childLoaf.parentBakeUuid)
        assertEquals(updatedParent.batchUuid, childLoaf.batchUuid)
        assertEquals(2, updatedParent.loafCount)
        assertEquals(1000, updatedParent.flourGrams)
        assertEquals(1, childLoaf.loafCount)
        assertEquals(500, childLoaf.flourGrams)
        assertEquals(1, childLoaf.tempSamples.size)
    }

    @Test
    fun bakeExtrasCodecBackwardCompatibleWithLegacy17And21FieldsAndRoundTripsV4() {
        val core = BakeSessionCodec.encode(listOf(BakeSession(id = "b1"), BakeSession(id = "b2")))

        // Legacy 17-field extras line (no ambient temp, no oven deltas, no v4 lineage/samples)
        val legacy17 = "b1\tclassic_country\t46\t46\t8\t72.0\t72.0\t0\t\t\t0\t4\t20\t300\t720\t50\t60"
        // Legacy 21-field extras line (with ambient temp + oven deltas, no v4 fields)
        val legacy21 = "b2\trye_wheat\t65\t15\t20\t76.0\t76.0\t0\t\t\t0\t6\t25\t280\t900\t52\t60\t24.5\t2\t-1\t1"
        val hydratedLegacy = BakeExtrasCodec.hydrate(
            BakeSessionCodec.decode(core),
            "$legacy17\n$legacy21"
        )
        val b1 = hydratedLegacy.first { it.id == "b1" }
        assertEquals(ScalingCalculator.DEFAULT_AMBIENT_TEMP_C, b1.ambientTempC, 1e-6)
        assertNull(b1.parentBakeUuid)
        assertEquals("", b1.batchUuid)
        assertEquals(1, b1.version)
        assertTrue(b1.shareWithFamily)
        assertTrue(b1.tempSamples.isEmpty())

        val b2 = hydratedLegacy.first { it.id == "b2" }
        assertEquals(24.5, b2.ambientTempC, 1e-6)
        assertEquals(2, b2.ovenClosedDeltaMin)
        assertEquals(-1, b2.ovenOpenDeltaMin)
        assertEquals(1, b2.ovenUpsideDownDeltaMin)
        assertNull(b2.parentBakeUuid)

        // Full v4 round-trip
        val t0 = 1_735_400_000_000L
        val v4Bake = BakeSession(
            id = "b-v4",
            parentBakeUuid = "parent-123",
            batchUuid = "batch-123",
            version = 7,
            shareWithFamily = false,
            lastUpdatedByName = "Argan",
            tempSamples = listOf(TempSample(0L, 21.5), TempSample(3_600_000L, 24.0)),
            forecastPoints = listOf(HourlyTempForecast(t0, 22.5), HourlyTempForecast(t0 + 3_600_000L, 23.0))
        )
        val encodedV4 = BakeExtrasCodec.encode(listOf(v4Bake))
        val restoredV4 = BakeExtrasCodec.hydrate(listOf(BakeSession(id = "b-v4")), encodedV4).first()
        assertEquals("parent-123", restoredV4.parentBakeUuid)
        assertEquals("batch-123", restoredV4.batchUuid)
        assertEquals(7, restoredV4.version)
        assertFalse(restoredV4.shareWithFamily)
        assertEquals("Argan", restoredV4.lastUpdatedByName)
        assertEquals(2, restoredV4.tempSamples.size)
        assertEquals(24.0, restoredV4.tempSamples[1].tempC, 1e-6)
        assertEquals(2, restoredV4.forecastPoints.size)
        assertEquals(23.0, restoredV4.forecastPoints[1].kitchenTempC, 1e-6)
    }

    @Test
    fun dataStoreMapsGuestDefaultsAndAuthFamilySession() {
        val guest = SourdoughDataStore.mapValuesToState()
        assertFalse(guest.isSignedIn)
        assertNull(guest.authToken)
        assertNull(guest.authUser)
        assertNull(guest.familyState)

        val user = AuthUserProfile(
            userUuid = "user-1",
            email = "baker@example.com",
            displayName = "Alice",
            leaderboardOptIn = true,
            familyId = 3,
            familyName = "Home Kitchen"
        )
        val family = FamilyInfo(
            id = 3,
            familyUuid = "fam-3",
            name = "Home Kitchen",
            inviteCode = "XYZ123",
            role = "owner",
            members = listOf(FamilyMember(userUuid = "user-1", displayName = "Alice", role = "owner"))
        )
        val signedIn = SourdoughDataStore.mapValuesToState(
            authToken = "tok-abc",
            authUserJson = BakeJsonCodec.serializeAuthUserProfile(user),
            familyInfoJson = BakeJsonCodec.serializeFamilyInfo(family)
        )
        assertTrue(signedIn.isSignedIn)
        assertEquals("tok-abc", signedIn.authToken)
        assertEquals("Alice", signedIn.authUser?.displayName)
        assertEquals("XYZ123", signedIn.familyState?.inviteCode)
        assertEquals(1, signedIn.familyState?.members?.size)
    }

    @Test
    fun v4JsonCodecsParseExpandedStatsLeaderboardAndFamilyPayloads() {
        val statsJson = """
            {
              "total_bakes": 4,
              "completed_bakes": 3,
              "active_bakes": 1,
              "total_loaves": 6,
              "total_flour_grams": 3000,
              "total_dough_weight_grams": 5826,
              "avg_flour_grams": 750.0,
              "avg_hydration_pct": 74.0,
              "avg_prep_time_minutes": 1100.0,
              "total_photos": 2,
              "total_batches": 2,
              "completed_loaves": 5,
              "avg_bulk_minutes": 295.5,
              "avg_ambient_temp_c": 22.8,
              "avg_cold_proof_minutes": 840.0,
              "avg_bake_minutes": 51.0,
              "cadence": {
                "bakes_last_7_days": 2,
                "bakes_last_30_days": 4,
                "loaves_last_30_days": 6,
                "current_weekly_streak": 3,
                "longest_weekly_streak": 5
              },
              "weekly_loaf_output": [
                {"week": "2026-W52", "loaves": 3, "flour_grams": 1500}
              ],
              "fermentation_velocity_points": [
                {"bake_uuid": "b-1", "cooked_date": "2026-12-25T09:00:00Z", "ambient_temp_c": 23.0, "bulk_minutes": 280, "hydration_pct": 74.0, "preset_id": "classic_country"}
              ],
              "cold_proof_distribution": {
                "under_8h": 1,
                "optimal_8_16h": 2,
                "optimal_16_24h": 1,
                "over_24h": 0
              },
              "single_vs_multi_loaf": {
                "single_loaf_batches": 1,
                "multi_loaf_batches": 1,
                "total_batches": 2
              },
              "hydration_sweet_spot": {
                "min_pct": 72.0,
                "max_pct": 78.0,
                "avg_pct": 74.0,
                "most_common_pct": 74.0
              },
              "outcome_breakdown": [
                {"outcome": "great", "count": 3},
                {"outcome": "unknown", "count": 1}
              ],
              "flour_mix_totals": {"white_wheat_grams": 1380.0, "wholemeal_grams": 1380.0, "rye_grams": 240.0, "spelt_grams": 0.0, "seed_grams": 0.0},
              "preset_breakdown": [],
              "seed_breakdown": [],
              "recent_series": []
            }
        """.trimIndent()

        val stats = BakeJsonCodec.parseStatsResponse(statsJson)
        assertEquals(2, stats.totalBatches)
        assertEquals(5, stats.completedLoaves)
        assertEquals(295.5, stats.avgBulkMinutes, 1e-6)
        assertEquals(22.8, stats.avgAmbientTempC!!, 1e-6)
        assertEquals(3, stats.cadence.currentWeeklyStreak)
        assertEquals(5, stats.cadence.longestWeeklyStreak)
        assertEquals("2026-W52", stats.weeklyLoafOutput.first().week)
        assertEquals(280, stats.fermentationVelocityPoints.first().bulkMinutes)
        assertEquals(2, stats.coldProofDistribution.optimal8To16h)
        assertEquals(1, stats.singleVsMultiLoaf.multiLoafBatches)
        assertEquals(78.0, stats.hydrationSweetSpot.maxPct, 1e-6)
        assertEquals("great", stats.outcomeBreakdown.first().outcome)

        val payload = BakeSyncFormatter.buildBakeRecord(
            BakeSession(
                id = "s1",
                serverUuid = "u-1",
                parentBakeUuid = "p-0",
                batchUuid = "b-0",
                version = 3,
                ovenClosedDeltaMin = 2,
                tempSamples = listOf(TempSample(0L, 22.0)),
                forecastPoints = listOf(HourlyTempForecast(1_735_400_000_000L, 23.0))
            ),
            AppLanguage.EN,
            1_735_400_000_000L,
            expectedVersion = 2
        )
        val payloadJson = BakeJsonCodec.serializeBakePayload(payload)
        assertTrue(payloadJson.contains("\"parent_bake_uuid\":\"p-0\""))
        assertTrue(payloadJson.contains("\"batch_uuid\":\"b-0\""))
        assertTrue(payloadJson.contains("\"expected_version\":2"))
        assertTrue(payloadJson.contains("\"oven_closed_delta_min\":2"))
        assertTrue(payloadJson.contains("\"temp_samples\":[{\"elapsed_ms\":0,\"temp_c\":22.0}]"))
        assertTrue(payloadJson.contains("\"forecast_points\":[{\"epoch_ms\":1735400000000,\"kitchen_temp_c\":23.0}]"))
    }

    @Test
    fun repositoryHandlesAuthLeaderboardFamilyAnd409Conflict() = runBlocking {
        val sampleBakeJson = """
            {
              "id": 11,
              "bake_uuid": "fam-bake-1",
              "bread_cooked": "Family Loaf",
              "date": "2026-12-28T10:00:00Z",
              "weight_grams": 971,
              "prep_time_minutes": 120,
              "loaf_count": 1,
              "flour_grams": 500,
              "slot": 0,
              "bake_stage": "bulk_fermentation",
              "oven_phase": "closed",
              "timer_status": "running",
              "accumulated_prep_ms": 0,
              "checked_steps": [1, 2],
              "checked_ingredients": ["flour"],
              "parent_bake_uuid": null,
              "batch_uuid": "fam-bake-1",
              "user_uuid": "user-1",
              "family_id": 5,
              "share_with_family": true,
              "version": 4,
              "last_updated_by_name": "Bob",
              "oven_closed_delta_min": 1,
              "oven_open_delta_min": 0,
              "oven_upside_down_delta_min": 0,
              "temp_samples": [{"elapsed_ms": 0, "temp_c": 22.0}],
              "forecast_points": [{"epoch_ms": 1735400000000, "kitchen_temp_c": 22.5}],
              "created_at": "2026-12-28T10:00:00Z",
              "updated_at": "2026-12-28T12:00:00Z"
            }
        """.trimIndent()

        val observedAuthHeaders = mutableListOf<String?>()
        val server = LocalV4TestServer { method, path, headers, _ ->
            observedAuthHeaders += headers["authorization"]
            when {
                method == "POST" && path == "/api/v1/auth/google" -> 200 to """
                    {"token":"tok-99","expires_at":"2027-01-27T00:00:00Z","user":{"user_uuid":"user-1","email":"a@b.com","display_name":"Alice","avatar_url":"","leaderboard_opt_in":true,"family_id":null,"family_name":null}}
                """.trimIndent()
                method == "GET" && path == "/api/v1/me" -> 200 to """
                    {"user":{"user_uuid":"user-1","email":"a@b.com","display_name":"Alice","avatar_url":"","leaderboard_opt_in":true,"family_id":5,"family_name":"Hearth"}}
                """.trimIndent()
                method == "PUT" && path == "/api/v1/me" -> 200 to """
                    {"user":{"user_uuid":"user-1","email":"a@b.com","display_name":"Alice Updated","avatar_url":"","leaderboard_opt_in":false,"family_id":5,"family_name":"Hearth"}}
                """.trimIndent()
                method == "GET" && path.startsWith("/api/v1/leaderboard") -> 200 to """
                    {"period":"30d","my_rank":1,"entries":[{"rank":1,"user_uuid":"user-1","display_name":"Alice","avatar_url":"","total_loaves":12,"total_batches":8,"total_flour_grams":6000,"current_weekly_streak":3,"avg_hydration_pct":75.0}]}
                """.trimIndent()
                method == "GET" && path == "/api/v1/users/user-private/stats" -> 403 to """
                    {"error":"User stats are private."}
                """.trimIndent()
                method == "POST" && path == "/api/v1/families" -> 201 to """
                    {"family":{"id":5,"family_uuid":"fam-5","name":"Hearth","invite_code":"ABC123","role":"owner","members":[{"user_uuid":"user-1","display_name":"Alice","avatar_url":"","role":"owner","joined_at":"2026-12-28T10:00:00Z"}]}}
                """.trimIndent()
                method == "GET" && path == "/api/v1/families/current/bakes" -> 200 to """
                    {"family":{"id":5,"family_uuid":"fam-5","name":"Hearth","invite_code":"ABC123","role":"owner","members":[]},"bakes":[$sampleBakeJson],"count":1}
                """.trimIndent()
                method == "POST" && path == "/api/v1/families/current/bakes/fam-bake-1/actions" -> 409 to """
                    {"error":"Version conflict","bake":$sampleBakeJson}
                """.trimIndent()
                else -> 404 to """{"error":"Not found"}"""
            }
        }
        server.start()
        try {
            val repo = BakeSyncRepository(
                ioDispatcher = Dispatchers.IO,
                googleWebClientId = "test-google-web-client-id"
            )
            assertEquals("test-google-web-client-id", repo.googleWebClientId)

            val auth = repo.signInWithGoogle(server.baseUrl, "mock-id-token")
            assertTrue(auth is BakeSyncResult.Success)
            val session = (auth as BakeSyncResult.Success).data
            assertEquals("tok-99", session.token)
            assertEquals("Alice", session.user.displayName)

            val me = repo.fetchMe(server.baseUrl, session.token)
            assertTrue(me is BakeSyncResult.Success)
            assertEquals("Hearth", (me as BakeSyncResult.Success).data.familyName)

            val updatedMe = repo.updateMe(
                baseUrl = server.baseUrl,
                authToken = session.token,
                displayName = "Alice Updated",
                leaderboardOptIn = false
            )
            assertTrue(updatedMe is BakeSyncResult.Success)
            assertEquals("Alice Updated", (updatedMe as BakeSyncResult.Success).data.displayName)
            assertFalse(updatedMe.data.leaderboardOptIn)

            val lb = repo.fetchLeaderboard(server.baseUrl, period = "30d", authToken = session.token)
            assertTrue(lb is BakeSyncResult.Success)
            assertEquals(1, (lb as BakeSyncResult.Success).data.myRank)
            assertEquals(12, lb.data.entries.first().totalLoaves)

            val privStats = repo.fetchUserStats(server.baseUrl, "user-private", authToken = session.token)
            assertTrue(privStats is BakeSyncResult.Failure)
            assertEquals(403, (privStats as BakeSyncResult.Failure).httpStatus)

            val fam = repo.createFamily(server.baseUrl, session.token, "Hearth")
            assertTrue(fam is BakeSyncResult.Success)
            assertEquals("ABC123", (fam as BakeSyncResult.Success).data.inviteCode)

            val famBakes = repo.fetchFamilyBakes(server.baseUrl, session.token)
            assertTrue(famBakes is BakeSyncResult.Success)
            val remoteBake = (famBakes as BakeSyncResult.Success).data.bakes.first()
            assertEquals(4, remoteBake.version)
            assertEquals("Bob", remoteBake.lastUpdatedByName)
            assertEquals(1, remoteBake.ovenClosedDeltaMin)
            assertEquals(1, remoteBake.tempSamples.size)
            assertEquals(1, remoteBake.forecastPoints.size)

            val conflict = repo.performFamilyBakeAction(
                server.baseUrl,
                session.token,
                "fam-bake-1",
                FamilyBakeActionRequest(action = "toggle_fold", expectedVersion = 2, stepId = 3, checked = true)
            )
            assertTrue(conflict is BakeSyncResult.Failure)
            val conflictFail = conflict as BakeSyncResult.Failure
            assertEquals(409, conflictFail.httpStatus)
            assertNotNull(conflictFail.conflictBake)
            assertEquals(4, conflictFail.conflictBake!!.version)
            assertEquals("Bob", conflictFail.conflictBake!!.lastUpdatedByName)

            assertTrue(observedAuthHeaders.contains("Bearer tok-99"))
        } finally {
            server.stop()
        }
    }

    @Test
    fun v4StringsAreNonBlankInEnglishAndFrench() {
        val en = Strings.forLang(AppLanguage.EN)
        val fr = Strings.forLang(AppLanguage.FR)

        for ((lang, v4) in listOf(AppLanguage.EN to en.v4, AppLanguage.FR to fr.v4)) {
            val stringProps = CrumbV4Strings::class.java.declaredFields
                .filter { it.type == String::class.java }
            assertTrue(stringProps.isNotEmpty())
            for (field in stringProps) {
                field.isAccessible = true
                val value = field.get(v4) as? String
                assertNotNull("Missing v4.${field.name} for $lang", value)
                assertTrue("Blank v4.${field.name} for $lang", !value.isNullOrBlank())
            }
        }

        assertTrue(en.v4.shapingPerLoafReadout(3, 971, 2913).contains("971g"))
        assertTrue(fr.v4.shapingPerLoafReadout(3, 971, 2913).contains("971g"))
        assertTrue(en.v4.shapingPerLoafReadout(1, 971, 971).contains("971g"))
    }

    @Test
    fun localAuthCodecAndRepositorySupportStandaloneLocalSignInAndStrictErrorPropagation() = runBlocking {
        val json = BakeJsonCodec.serializeLocalAuthRequest(
            displayName = "  Crumb Baker  ",
            email = "crumb@local.crumb",
            leaderboardOptIn = false
        )
        assertTrue(json.contains("\"display_name\":\"Crumb Baker\""))
        assertTrue(json.contains("\"email\":\"crumb@local.crumb\""))
        assertTrue(json.contains("\"leaderboard_opt_in\":false"))

        val recordedRequests = mutableListOf<Pair<String, String>>()
        var nextLocalStatus = 200
        var nextLocalBody = """
            {"token":"local-tok-1","expires_at":"2027-01-27T00:00:00Z","user":{"user_uuid":"local-u-1","email":"crumb@local.crumb","display_name":"Crumb Baker","avatar_url":"","leaderboard_opt_in":true,"family_id":null,"family_name":null}}
        """.trimIndent()
        var legacyGoogleStatus = 200

        val server = LocalV4TestServer { method, path, _, body ->
            recordedRequests += path to body
            when {
                method == "POST" && path == "/api/v1/auth/local" -> nextLocalStatus to nextLocalBody
                method == "POST" && path == "/api/v1/auth/google" -> legacyGoogleStatus to """
                    {"token":"legacy-mock-tok","expires_at":"2027-01-27T00:00:00Z","user":{"user_uuid":"mock-u-1","email":"crumb@local.crumb","display_name":"Crumb Baker","avatar_url":"","leaderboard_opt_in":true,"family_id":null,"family_name":null}}
                """.trimIndent()
                else -> 404 to """{"error":"Not found"}"""
            }
        }
        server.start()
        try {
            val repo = BakeSyncRepository(ioDispatcher = Dispatchers.IO)

            // 1. Primary path: POST /api/v1/auth/local succeeds (200) and omits email when null
            val ok = repo.signInLocal(server.baseUrl, "Crumb Baker", "crumb@local.crumb")
            assertTrue(ok is BakeSyncResult.Success)
            val okData = (ok as BakeSyncResult.Success).data
            assertEquals("local-tok-1", okData.token)
            assertEquals("Crumb Baker", okData.user.displayName)
            assertEquals(listOf("/api/v1/auth/local"), recordedRequests.map { it.first })

            recordedRequests.clear()
            val okNoEmail = repo.signInLocal(server.baseUrl, "面包", null)
            assertTrue(okNoEmail is BakeSyncResult.Success)
            assertFalse(recordedRequests.single().second.contains("\"email\""))

            // 2. 400 / 403 / 503 MUST NOT fall back to /api/v1/auth/google
            for ((errStatus, errMsg) in listOf(
                400 to "display_name is required.",
                403 to "Local test sign-in is disabled on this server.",
                503 to "Auth unavailable"
            )) {
                recordedRequests.clear()
                nextLocalStatus = errStatus
                nextLocalBody = """{"error":"$errMsg"}"""
                val err = repo.signInLocal(server.baseUrl, "Crumb Baker")
                assertTrue("Expected Failure for $errStatus", err is BakeSyncResult.Failure)
                val fail = err as BakeSyncResult.Failure
                assertEquals(errStatus, fail.httpStatus)
                assertEquals(errMsg, fail.message)
                assertEquals(listOf("/api/v1/auth/local"), recordedRequests.map { it.first })
            }

            // 3. 404 from legacy server falls back to /api/v1/auth/google with mock: token
            recordedRequests.clear()
            nextLocalStatus = 404
            nextLocalBody = """{"error":"Not found"}"""
            val fallback = repo.signInLocal(server.baseUrl, "Crumb Baker")
            assertTrue(fallback is BakeSyncResult.Success)
            assertEquals("legacy-mock-tok", (fallback as BakeSyncResult.Success).data.token)
            assertEquals(
                listOf("/api/v1/auth/local", "/api/v1/auth/google"),
                recordedRequests.map { it.first }
            )
            assertTrue(recordedRequests[1].second.contains("\"id_token\":\"mock:"))
        } finally {
            server.stop()
        }
    }

    private class LocalV4TestServer(
        private val handler: (String, String, Map<String, String>, String) -> Pair<Int, String>
    ) {
        private val serverSocket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newCachedThreadPool()
        private val running = AtomicBoolean(true)

        val baseUrl: String get() = "http://127.0.0.1:${serverSocket.localPort}"

        fun start() {
            executor.submit {
                while (running.get()) {
                    val socket = try {
                        serverSocket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.submit {
                        socket.use { client ->
                            val input = BufferedInputStream(client.getInputStream())
                            val headers = mutableMapOf<String, String>()
                            val requestLine = readAsciiLine(input) ?: return@use
                            val parts = requestLine.split(" ")
                            if (parts.size < 2) return@use
                            val method = parts[0]
                            val path = parts[1]

                            while (true) {
                                val line = readAsciiLine(input) ?: break
                                if (line.isEmpty()) break
                                val idx = line.indexOf(':')
                                if (idx > 0) {
                                    headers[line.substring(0, idx).trim().lowercase()] =
                                        line.substring(idx + 1).trim()
                                }
                            }
                            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                            val bodyBytes = ByteArray(contentLength)
                            var offset = 0
                            while (offset < contentLength) {
                                val read = input.read(bodyBytes, offset, contentLength - offset)
                                if (read <= 0) break
                                offset += read
                            }
                            val body = String(bodyBytes, 0, offset, Charsets.UTF_8)
                            val (status, respBody) = handler(method, path, headers, body)
                            val respBytes = respBody.toByteArray(Charsets.UTF_8)
                            val headerStr =
                                "HTTP/1.1 $status OK\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${respBytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                            client.getOutputStream().write(headerStr.toByteArray(Charsets.US_ASCII))
                            client.getOutputStream().write(respBytes)
                            client.getOutputStream().flush()
                        }
                    }
                }
            }
        }

        fun stop() {
            running.set(false)
            try {
                serverSocket.close()
            } catch (_: Exception) {
            }
            executor.shutdownNow()
        }

        private fun readAsciiLine(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b < 0) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) break
                if (b != '\r'.code) sb.append(b.toChar())
            }
            return sb.toString()
        }
    }
}
