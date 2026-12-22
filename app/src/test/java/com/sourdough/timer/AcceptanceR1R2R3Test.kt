package com.sourdough.timer

import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.isTargetValidForState
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.TimeZone

class AcceptanceR1R2R3Test {

    // ---------------------------------------------------------------------
    // R1: Media notification, daily feed reminder, and audio focus contracts
    // ---------------------------------------------------------------------

    @Test
    fun r1OngoingBakeSummaryTracksAllActiveAndInactiveStagesBilingually() {
        val t0 = 1_700_000_000_000L

        // Active stages produce active summaries; paused state reflects paused subtitle
        val bulkPaused = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                flourGrams = 600,
                loafCount = 1,
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.PAUSED,
                pausedElapsedMs = 30 * 60_000L
            ),
            t0
        )
        assertTrue(bulkPaused.isActive)
        assertFalse(bulkPaused.isRunning)
        assertEquals(304 * 60_000L, bulkPaused.totalMs)
        assertEquals("Paused", bulkPaused.subtitle)

        // All 3 oven phases auto-advance continuously from elapsed time with distinct temperatures
        val ovenTimings = ScalingCalculator.timings(500, 1)
        val phaseOffsets = mapOf(
            OvenPhase.CLOSED to 60_000L,
            OvenPhase.OPEN to ovenTimings.ovenPhaseStartOffsetMs(OvenPhase.OPEN) + 60_000L,
            OvenPhase.UPSIDE_DOWN to ovenTimings.ovenPhaseStartOffsetMs(OvenPhase.UPSIDE_DOWN) + 60_000L
        )
        for ((phase, elapsed) in phaseOffsets) {
            val runningOven = buildOngoingBakeSummary(
                SourdoughState(
                    lang = AppLanguage.FR,
                    flourGrams = 500,
                    loafCount = 1,
                    bakeStage = BakeStage.BAKING,
                    ovenPhase = OvenPhase.CLOSED,
                    status = TimerStatus.RUNNING,
                    startTimestamp = t0
                ),
                t0 + elapsed
            )
            assertTrue(runningOven.isActive)
            assertTrue(runningOven.isRunning)
            assertFalse(runningOven.usesChronometer)
            assertEquals(ovenTimings.totalBakingDurationMs, runningOven.totalMs)
            val expectedTemp = ovenTimings.ovenTempC(phase)
            assertTrue(runningOven.subtitle.contains("${expectedTemp}°C"))
        }

        // Finished baking with unconfirmed bread keeps overtime chronometer notification active
        val finishedOvenStart = t0 - (ovenTimings.totalBakingDurationMs + 90_000L)
        val ovenOvertimeSummary = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                flourGrams = 500,
                loafCount = 1,
                bakeStage = BakeStage.BAKING,
                status = TimerStatus.FINISHED,
                startTimestamp = finishedOvenStart
            ),
            t0
        )
        assertTrue(ovenOvertimeSummary.isActive)
        assertTrue(ovenOvertimeSummary.usesChronometer)
        assertEquals(90_000L, ovenOvertimeSummary.elapsedMs)

        // Cold proof uses chronometer mode with totalMs = 0L and startTimestampMs = fridgeStartTimestamp
        val fridgeStart = t0 - 2 * 3_600_000L
        val coldProof = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.FR,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = fridgeStart,
                status = TimerStatus.RUNNING,
                startTimestamp = fridgeStart
            ),
            t0
        )
        assertTrue(coldProof.isActive)
        assertTrue(coldProof.isRunning)
        assertTrue(coldProof.usesChronometer)
        assertEquals(0L, coldProof.totalMs)
        assertEquals(fridgeStart, coldProof.startTimestampMs)
        assertEquals(2 * 3_600_000L, coldProof.elapsedMs)

        // IDLE in shaping/baking and COMPLETED must deactivate notification
        assertFalse(
            buildOngoingBakeSummary(
                SourdoughState(bakeStage = BakeStage.FIRST_SHAPING, status = TimerStatus.IDLE),
                t0
            ).isActive
        )
        assertFalse(
            buildOngoingBakeSummary(
                SourdoughState(bakeStage = BakeStage.BAKING, status = TimerStatus.FINISHED),
                t0
            ).isActive
        )
        assertFalse(
            buildOngoingBakeSummary(
                SourdoughState(bakeStage = BakeStage.COMPLETED, status = TimerStatus.FINISHED),
                t0
            ).isActive
        )
    }

    @Test
    fun r1FeedReminderSchedulingBoundaryAndPersistenceRoundTrip() {
        val utc = TimeZone.getTimeZone("UTC")
        // Midnight / 23:59 / out-of-range hour & minute clamping
        val lateNight = calendarAt(utc, 2026, Calendar.FEBRUARY, 28, 23, 59, 0)
        val expectedMar1 = calendarAt(utc, 2026, Calendar.MARCH, 1, 0, 0, 0)
        assertEquals(
            expectedMar1,
            AlarmScheduler.computeNextFeedReminderAtMs(lateNight, -5, -10, utc)
        )

        val sameDayMaxClamped = calendarAt(utc, 2026, Calendar.MAY, 10, 12, 0, 0)
        val expected2359 = calendarAt(utc, 2026, Calendar.MAY, 10, 23, 59, 0)
        assertEquals(
            expected2359,
            AlarmScheduler.computeNextFeedReminderAtMs(sameDayMaxClamped, 40, 99, utc)
        )

        val persisted = SourdoughDataStore.mapValuesToState(
            feedReminderEnabled = false,
            feedReminderHour = 7,
            feedReminderMinute = 45,
            muted = true
        )
        assertFalse(persisted.feedReminderEnabled)
        assertEquals(7, persisted.feedReminderHour)
        assertEquals(45, persisted.feedReminderMinute)
        assertTrue(persisted.muted)

        // Bake reset must NOT disable or alter feed reminder settings or mute state
        val afterReset = persisted.afterReset()
        assertFalse(afterReset.feedReminderEnabled)
        assertEquals(7, afterReset.feedReminderHour)
        assertEquals(45, afterReset.feedReminderMinute)
        assertTrue(afterReset.muted)
    }

    @Test
    fun r1AudioFocusIsolationFeedReminderSeparationAndBootRecoveryContracts() {
        val mainDir = locateAppMainDir()

        val playbackService = File(mainDir, "java/com/sourdough/timer/alarm/AlarmPlaybackService.kt").readText()
        assertTrue(playbackService.contains("AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE"))
        assertTrue(playbackService.contains("requestAudioFocus("))
        assertTrue(playbackService.contains("abandonAudioFocusRequest("))

        val mediaSessionMgr = File(mainDir, "java/com/sourdough/timer/alarm/BakeMediaSessionManager.kt").readText()
        assertFalse(mediaSessionMgr.contains("requestAudioFocus"))
        assertFalse(mediaSessionMgr.contains("AudioFocusRequest"))

        val schedulerSrc = File(mainDir, "java/com/sourdough/timer/alarm/AlarmScheduler.kt").readText()
        assertTrue(schedulerSrc.contains("cancelBakeAlarms"))
        assertTrue(schedulerSrc.contains("cancelFeedReminder"))
        assertFalse(
            "Bake alarm target IDs must stay distinct from FEED_REMINDER_REQUEST_CODE",
            BakeAlarmTarget.ALL_ALARM_TARGET_IDS.any {
                BakeAlarmTarget.REQUEST_CODE_BASE + it == AlarmScheduler.FEED_REMINDER_REQUEST_CODE
            }
        )

        val bootSrc = File(mainDir, "java/com/sourdough/timer/alarm/BootReceiver.kt").readText()
        assertTrue(bootSrc.contains("scheduleFeedReminder"))
        assertTrue(bootSrc.contains("BakeStage.FIRST_SHAPING"))
        assertTrue(bootSrc.contains("BakeStage.BAKING"))
        assertTrue(bootSrc.contains("scaledBulkDurationMs"))

        val manifest = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains(".alarm.FeedReminderReceiver"))
        assertTrue(manifest.contains(".alarm.BootReceiver"))

        // Action icons exist as real drawable resources
        assertTrue(File(mainDir, "res/drawable/ic_notif_pause.xml").exists())
        assertTrue(File(mainDir, "res/drawable/ic_notif_play.xml").exists())
    }

    // ---------------------------------------------------------------------
    // R2: Simplified UI removals, Recipe-first, Dark Mode, Expected Finish, Branding
    // ---------------------------------------------------------------------

    @Test
    fun r2RemovedUiComponentsAndLegacySubtitleAreAbsent() {
        val mainDir = locateAppMainDir()
        val timerScreen = File(mainDir, "java/com/sourdough/timer/ui/screens/TimerScreen.kt").readText()
        val headerAndTabs = File(mainDir, "java/com/sourdough/timer/ui/components/HeaderAndTabs.kt").readText()
        val viewModel = File(mainDir, "java/com/sourdough/timer/ui/SourdoughViewModel.kt").readText()
        val stringsKt = File(mainDir, "java/com/sourdough/timer/i18n/Strings.kt").readText()
        val stringsXml = File(mainDir, "res/values/strings.xml").readText()

        // Removed UI components & callbacks
        val forbiddenTokens = listOf(
            "NativeAlarmStatusCard",
            "AdjustStartCard",
            "Lock-screen alarms active",
            "Already started?",
            "Déjà commencé",
            "testSound",
            "BakeryDining"
        )
        for (token in forbiddenTokens) {
            assertFalse("Unexpected legacy UI token '$token' in TimerScreen.kt", timerScreen.contains(token))
            assertFalse("Unexpected legacy UI token '$token' in HeaderAndTabs.kt", headerAndTabs.contains(token))
            assertFalse("Unexpected legacy token '$token' in SourdoughViewModel.kt", viewModel.contains(token))
            assertFalse("Unexpected legacy token '$token' in Strings.kt", stringsKt.contains(token))
        }

        // Old branding absent; new Crumb branding & centered emblem present
        assertFalse(stringsXml.contains("Sourdough Timer"))
        assertFalse(stringsXml.contains("Levain &amp; Hearth"))
        assertTrue(stringsXml.contains("<string name=\"app_name\">Crumb</string>"))
        assertTrue(headerAndTabs.contains("ic_brand_emblem"))
        assertFalse(headerAndTabs.contains("appSubtitle"))
        assertTrue(File(mainDir, "res/drawable/ic_brand_emblem.xml").exists())

        // Dark mode resources & AlarmActivity themeMode wiring
        assertTrue(File(mainDir, "res/values-night/themes.xml").exists())
        val alarmActivity = File(mainDir, "java/com/sourdough/timer/ui/AlarmActivity.kt").readText()
        assertTrue(alarmActivity.contains("state.themeMode"))

        val mainActivity = File(mainDir, "java/com/sourdough/timer/ui/MainActivity.kt").readText()
        // Unified timeline removes dual SegmentedTabs chrome and consolidates settings
        assertFalse(mainActivity.contains("SegmentedTabs"))
        assertTrue(headerAndTabs.contains("SettingsDialog"))

        // Minimal stage cards: ExpectedFinishCallout removed, optional tips behind StageInfoDialog
        assertFalse(timerScreen.contains("ExpectedFinishCallout"))
        assertTrue(timerScreen.contains("StageInfoDialog"))
    }

    @Test
    fun r2ResetPreservesUserPreferencesAndReturnsToRecipeFirst() {
        val midBake = SourdoughState(
            lang = AppLanguage.EN,
            activeTab = AppTab.TIMER,
            themeMode = ThemeMode.DARK,
            flourGrams = 1500,
            loafCount = 3,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.OPEN,
            fridgeStartTimestamp = 1_700_000_000_000L,
            accumulatedPrepMs = 36_000_000L,
            status = TimerStatus.RUNNING,
            startTimestamp = 1_700_040_000_000L,
            pausedElapsedMs = 600_000L,
            checkedIds = setOf(21),
            triggeredIds = setOf(21, 22),
            activeAlertId = 22,
            muted = true,
            feedReminderEnabled = false,
            feedReminderHour = 8,
            feedReminderMinute = 15
        )

        val reset = midBake.afterReset()
        assertEquals(AppTab.RECIPE, reset.activeTab)
        assertEquals(BakeStage.PREPARATION, reset.bakeStage)
        assertEquals(OvenPhase.CLOSED, reset.ovenPhase)
        assertNull(reset.fridgeStartTimestamp)
        assertEquals(0L, reset.accumulatedPrepMs)
        assertEquals(TimerStatus.IDLE, reset.status)
        assertNull(reset.startTimestamp)
        assertEquals(0L, reset.pausedElapsedMs)
        assertTrue(reset.checkedIds.isEmpty())
        assertTrue(reset.triggeredIds.isEmpty())
        assertNull(reset.activeAlertId)
        assertFalse(reset.isScalingLocked())

        // User settings preserved across bake reset
        assertEquals(AppLanguage.EN, reset.lang)
        assertEquals(ThemeMode.DARK, reset.themeMode)
        assertEquals(1500, reset.flourGrams)
        assertEquals(3, reset.loafCount)
        assertTrue(reset.muted)
        assertFalse(reset.feedReminderEnabled)
        assertEquals(8, reset.feedReminderHour)
        assertEquals(15, reset.feedReminderMinute)
    }

    // ---------------------------------------------------------------------
    // R3: Arbitrary scaling, loaf count vs weight, full 6-stage workflow & alarms
    // ---------------------------------------------------------------------

    @Test
    fun r3ArbitraryFlourScalingTableDrivenConsistency() {
        data class Case(
            val flour: Int,
            val loaves: Int,
            val expectedTotalDough: Int,
            val expectedSalt: Int,
            val expectedStarter: Int,
            val expectedBulkMin: Int,
            val expectedShape1Min: Int,
            val expectedClosedMin: Int,
            val expectedClosedTemp: Int,
            val expectedOpenMin: Int,
            val expectedOpenTemp: Int,
            val expectedUpsideMin: Int,
            val expectedUpsideTemp: Int
        )

        val cases = listOf(
            // 500g / 1 loaf = 1.0x baseline
            Case(500, 1, 971, 11, 100, 300, 20, 20, 260, 20, 240, 10, 230),
            // 600g / 1 loaf = 1.2x single-loaf
            Case(600, 1, 1165, 13, 120, 304, 21, 22, 260, 22, 240, 11, 230),
            // 1500g / 3 loaves = 1.0x per-loaf timings, 3x linear ingredients
            Case(1500, 3, 2913, 33, 300, 300, 20, 20, 260, 20, 240, 10, 230),
            // 1500g / 1 loaf = 2.5x capped ratio (heaviest single loaf)
            Case(1500, 1, 2913, 33, 300, 330, 26, 32, 250, 35, 230, 15, 220),
            // 250g / 1 loaf = 0.5x mini loaf
            Case(250, 1, 486, 6, 50, 290, 18, 16, 260, 15, 240, 8, 230)
        )

        for (c in cases) {
            val ing = ScalingCalculator.ingredients(c.flour, c.loaves)
            assertEquals(c.flour, ing.whiteWheatGrams + ing.wholemealGrams + ing.ryeGrams)
            assertEquals(c.expectedTotalDough, ing.totalDoughWeightGrams)
            assertEquals(c.expectedSalt, ing.saltGrams)
            assertEquals(c.expectedStarter, ing.activeStarterGrams)

            val tm = ScalingCalculator.timings(c.flour, c.loaves)
            assertEquals(c.expectedBulkMin, tm.bulkMinutes)
            assertEquals(c.expectedShape1Min, tm.firstShapingMinutes)
            assertEquals(c.expectedClosedMin, tm.closedOvenMinutes)
            assertEquals(c.expectedClosedTemp, tm.closedOvenTempC)
            assertEquals(c.expectedOpenMin, tm.openOvenMinutes)
            assertEquals(c.expectedOpenTemp, tm.openOvenTempC)
            assertEquals(c.expectedUpsideMin, tm.upsideDownMinutes)
            assertEquals(c.expectedUpsideTemp, tm.upsideDownTempC)

            // Bulk steps strictly increasing (6 folds + end = 7 milestones) and ending at bulkMinutes
            val steps = ScalingCalculator.scaledBulkSteps(c.flour, c.loaves)
            assertEquals(7, steps.size)
            assertEquals(c.expectedBulkMin, steps.last().minutes)
            for (i in 1 until steps.size) {
                assertTrue(steps[i].minutes > steps[i - 1].minutes)
            }
        }
    }

    @Test
    fun r3AlarmTargetsAreUniqueCrossStageIsolatedAndLocalized() {
        val allIds = BakeAlarmTarget.ALL_ALARM_TARGET_IDS
        val state600 = SourdoughState(flourGrams = 600, loafCount = 1)
        val targets = allIds.mapNotNull { resolveAlarmTarget(it, state600) }
        assertEquals(allIds.size, targets.size)
        // Unique IDs and unique PendingIntent requestCodes
        assertEquals(allIds.size, targets.map { it.id }.toSet().size)
        assertEquals(allIds.size, targets.map { it.requestCode }.toSet().size)

        // Stage/phase validity cross-checks
        val bulk1 = resolveAlarmTarget(1, state600)!!
        val bulkFinal = resolveAlarmTarget(7, state600)!!
        val shape1 = resolveAlarmTarget(11, state600)!!
        val ovenClosed = resolveAlarmTarget(21, state600)!!
        val ovenOpen = resolveAlarmTarget(22, state600)!!
        val ovenUpside = resolveAlarmTarget(23, state600)!!
        val ovenOvertime = resolveAlarmTarget(24, state600)!!

        assertFalse(bulk1.stopsTimerOnTrigger)
        assertTrue(bulkFinal.stopsTimerOnTrigger)
        assertTrue(shape1.stopsTimerOnTrigger)
        // Closed and Open auto-advance continuously without stopping the oven timer
        assertFalse(ovenClosed.stopsTimerOnTrigger)
        assertFalse(ovenClosed.isFinalInStage)
        assertFalse(ovenOpen.stopsTimerOnTrigger)
        assertFalse(ovenOpen.isFinalInStage)
        assertTrue(ovenUpside.stopsTimerOnTrigger)
        assertTrue(ovenUpside.isFinalInStage)
        assertTrue(ovenOvertime.stopsTimerOnTrigger)
        assertTrue(ovenOvertime.isOvenSafetyAlarm)

        val stBulk = state600.updateActiveBake { it.copy(bakeStage = BakeStage.BULK_FERMENTATION) }
        val stShape1 = state600.updateActiveBake { it.copy(bakeStage = BakeStage.FIRST_SHAPING) }
        val stShape2 = state600.updateActiveBake { it.copy(bakeStage = BakeStage.SECOND_SHAPING) }
        val stFridge = state600.updateActiveBake { it.copy(bakeStage = BakeStage.COLD_PROOF) }
        val stOvenOpen = state600.updateActiveBake { it.copy(bakeStage = BakeStage.BAKING, ovenPhase = OvenPhase.OPEN) }

        assertTrue(isTargetValidForState(bulk1, stBulk))
        assertFalse(isTargetValidForState(shape1, stBulk))
        assertFalse(isTargetValidForState(ovenClosed, stBulk))

        assertTrue(isTargetValidForState(shape1, stShape1))
        assertFalse(isTargetValidForState(bulkFinal, stShape1))

        for (t in targets) {
            assertFalse(isTargetValidForState(t, stShape2))
            assertFalse(isTargetValidForState(t, stFridge))
        }

        // All oven phase targets + overtime safety target are valid throughout continuous BAKING
        assertTrue(isTargetValidForState(ovenClosed, stOvenOpen))
        assertTrue(isTargetValidForState(ovenOpen, stOvenOpen))
        assertTrue(isTargetValidForState(ovenUpside, stOvenOpen))
        assertTrue(isTargetValidForState(ovenOvertime, stOvenOpen))

        // Bilingual non-empty titles & subtitles for every target
        val now = 1_700_000_000_000L
        for (lang in AppLanguage.entries) {
            val strings = Strings.forLang(lang)
            for (t in targets) {
                assertTrue(t.alertTitle(lang, strings).isNotBlank())
                assertTrue(t.alertSubtitle(now, lang, strings).isNotBlank())
            }
        }
    }

    @Test
    fun r3EdgeCasesPausedElapsedClampingFridgeClockSkewAndDataStoreRoundTrip() {
        val now = 1_700_000_000_000L

        // Paused elapsed time clamped to stage duration
        val pausedOver = SourdoughState(
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.FIRST_SHAPING,
            status = TimerStatus.PAUSED,
            pausedElapsedMs = 99 * 60_000L
        )
        assertEquals(20 * 60_000L, pausedOver.currentStageElapsedMs(now))

        // Fridge chronometer resists future timestamp / negative clock skew
        val futureFridge = SourdoughState(
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = now + 60_000L
        )
        assertEquals(0L, futureFridge.fridgeElapsedMs(now))

        // Full DataStore mapping round-trip for R1+R2+R3 fields
        val mapped = SourdoughDataStore.mapValuesToState(
            langCode = "en",
            activeTabCode = "timer",
            themeModeCode = "dark",
            flourGrams = 600,
            loafCount = 2,
            bakeStageCode = "baking",
            ovenPhaseCode = "upside_down",
            rawFridgeStart = null,
            accumulatedPrepMs = 54_000_000L,
            statusCode = "running",
            rawStart = now - 120_000L,
            pausedElapsedMs = 0L,
            checkedIds = setOf("21", "22"),
            triggeredIds = setOf("21", "22"),
            rawActiveAlert = 22,
            muted = true,
            feedReminderEnabled = true,
            feedReminderHour = 8,
            feedReminderMinute = 30
        )
        assertEquals(AppLanguage.EN, mapped.lang)
        assertEquals(AppTab.TIMER, mapped.activeTab)
        assertEquals(ThemeMode.DARK, mapped.themeMode)
        assertEquals(600, mapped.flourGrams)
        assertEquals(2, mapped.loafCount)
        assertEquals(BakeStage.BAKING, mapped.bakeStage)
        assertEquals(OvenPhase.UPSIDE_DOWN, mapped.ovenPhase)
        assertEquals(54_000_000L, mapped.accumulatedPrepMs)
        assertEquals(TimerStatus.RUNNING, mapped.status)
        assertEquals(setOf(21, 22), mapped.checkedIds)
        assertEquals(22, mapped.activeAlertId)
        assertTrue(mapped.muted)
        assertTrue(mapped.feedReminderEnabled)
        assertEquals(8, mapped.feedReminderHour)
        assertEquals(30, mapped.feedReminderMinute)
        assertTrue(mapped.isScalingLocked())
        // 600g / 2 loaves -> 300g per loaf -> 0.6x loafWeightRatio -> continuous oven 17m + 16m + 8m = 41m
        assertEquals(41 * 60_000L, activeStageDurationMs(mapped))
        assertEquals(54_120_000L, mapped.totalBakePrepMs(now))
        assertNotEquals(NotificationHelper.ONGOING_BAKE_CHANNEL_ID, NotificationHelper.FEED_REMINDER_CHANNEL_ID)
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

    private fun calendarAt(
        tz: TimeZone,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int
    ): Long = Calendar.getInstance(tz).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, day)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, second)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}
