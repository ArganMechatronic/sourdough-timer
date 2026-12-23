package com.sourdough.timer

import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.OngoingBakeSummary
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class NotificationAndReminderTest {

    @Test
    fun sourdoughStateFeedReminderDefaultsAreNineAmEnabled() {
        val defaults = SourdoughState()
        assertTrue(defaults.feedReminderEnabled)
        assertEquals(9, defaults.feedReminderHour)
        assertEquals(0, defaults.feedReminderMinute)
    }

    @Test
    fun computeNextFeedReminderSchedulesSameDayWhenInFuture() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = calendarAt(utc, 2026, Calendar.DECEMBER, 22, 8, 30, 0)
        val expected = calendarAt(utc, 2026, Calendar.DECEMBER, 22, 9, 0, 0)

        val actual = AlarmScheduler.computeNextFeedReminderAtMs(now, 9, 0, utc)
        assertEquals(expected, actual)
    }

    @Test
    fun computeNextFeedReminderRollsToNextDayWhenAlreadyPassed() {
        val utc = TimeZone.getTimeZone("UTC")
        val now = calendarAt(utc, 2026, Calendar.DECEMBER, 22, 10, 15, 0)
        val expected = calendarAt(utc, 2026, Calendar.DECEMBER, 23, 9, 0, 0)

        val actual = AlarmScheduler.computeNextFeedReminderAtMs(now, 9, 0, utc)
        assertEquals(expected, actual)
    }

    @Test
    fun computeNextFeedReminderRollsOverWithinOneSecondGraceAndYearEnd() {
        val utc = TimeZone.getTimeZone("UTC")
        val justBeforeTarget = calendarAt(utc, 2026, Calendar.DECEMBER, 22, 8, 59, 59) + 500L
        val expectedNextDay = calendarAt(utc, 2026, Calendar.DECEMBER, 23, 9, 0, 0)
        assertEquals(
            expectedNextDay,
            AlarmScheduler.computeNextFeedReminderAtMs(justBeforeTarget, 9, 0, utc)
        )

        val yearEndNow = calendarAt(utc, 2026, Calendar.DECEMBER, 31, 23, 30, 0)
        val expectedJan1 = calendarAt(utc, 2027, Calendar.JANUARY, 1, 9, 0, 0)
        assertEquals(
            expectedJan1,
            AlarmScheduler.computeNextFeedReminderAtMs(yearEndNow, 9, 0, utc)
        )
    }

    @Test
    fun ongoingBakeSummaryInactiveWhenIdleOrFinished() {
        val now = 1_700_000_000_000L

        val idleSummary = buildOngoingBakeSummary(
            SourdoughState(status = TimerStatus.IDLE, lang = AppLanguage.EN),
            now
        )
        assertFalse(idleSummary.isActive)
        assertFalse(idleSummary.isRunning)

        val finishedSummary = buildOngoingBakeSummary(
            SourdoughState(status = TimerStatus.FINISHED, lang = AppLanguage.FR),
            now
        )
        assertFalse(finishedSummary.isActive)
        assertFalse(finishedSummary.isRunning)
    }

    @Test
    fun ongoingBakeSummaryMapsRunningAndPausedStates() {
        val start = 1_700_000_000_000L
        val now = start + 25 * 60_000L

        val runningSummary = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.RUNNING,
                startTimestamp = start
            ),
            now
        )
        assertTrue(runningSummary.isActive)
        assertTrue(runningSummary.isRunning)
        assertFalse(runningSummary.usesChronometer)
        assertEquals(25 * 60_000L, runningSummary.elapsedMs)
        assertEquals(TOTAL_MS, runningSummary.totalMs)
        assertEquals(AppLanguage.EN, runningSummary.lang)
        assertEquals("Sourdough bake in progress", runningSummary.title)
        assertTrue(runningSummary.subtitle.contains("Stretch & Fold 1"))

        val pausedSummary = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.FR,
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.PAUSED,
                pausedElapsedMs = 45 * 60_000L
            ),
            now
        )
        assertTrue(pausedSummary.isActive)
        assertFalse(pausedSummary.isRunning)
        assertEquals(45 * 60_000L, pausedSummary.elapsedMs)
        assertEquals(TOTAL_MS, pausedSummary.totalMs)
        assertEquals(AppLanguage.FR, pausedSummary.lang)
        assertEquals("Panification en cours", pausedSummary.title)
        assertEquals("En pause", pausedSummary.subtitle)

        // Verify constructor seam accepts documented positional arguments
        val seamCheck = OngoingBakeSummary(
            isActive = true,
            isRunning = true,
            title = "Test",
            subtitle = "Sub",
            elapsedMs = 1000L,
            totalMs = 5000L,
            usesChronometer = false,
            lang = AppLanguage.EN
        )
        assertTrue(seamCheck.isActive)
    }

    @Test
    fun ongoingBakeSummarySupportsAllWorkflowStagesAndFridgeChronometer() {
        val base = 1_700_000_000_000L

        val firstShaping = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.FIRST_SHAPING,
                status = TimerStatus.RUNNING,
                startTimestamp = base
            ),
            base + 5 * 60_000L
        )
        assertTrue(firstShaping.isActive)
        assertTrue(firstShaping.isRunning)
        assertFalse(firstShaping.usesChronometer)
        assertEquals(20 * 60_000L, firstShaping.totalMs)

        val bannetonWaiting = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = null,
                status = TimerStatus.IDLE
            ),
            base
        )
        assertTrue(bannetonWaiting.isActive)
        assertFalse(bannetonWaiting.isRunning)

        val coldProof = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = base,
                status = TimerStatus.RUNNING,
                startTimestamp = base
            ),
            base + 3_600_000L
        )
        assertTrue(coldProof.isActive)
        assertTrue(coldProof.isRunning)
        assertTrue(coldProof.usesChronometer)
        assertEquals(base, coldProof.startTimestampMs)
        assertEquals(3_600_000L, coldProof.elapsedMs)

        val bakingOpen = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.BAKING,
                ovenPhase = OvenPhase.CLOSED,
                status = TimerStatus.RUNNING,
                startTimestamp = base
            ),
            base + 25 * 60_000L
        )
        assertTrue(bakingOpen.isActive)
        assertTrue(bakingOpen.isRunning)
        assertEquals(50 * 60_000L, bakingOpen.totalMs)
        assertTrue(bakingOpen.subtitle.contains("240°C"))

        val cooling = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COMPLETED,
                status = TimerStatus.RUNNING,
                startTimestamp = base
            ),
            base + 15 * 60_000L
        )
        assertTrue(cooling.isActive)
        assertTrue(cooling.isRunning)
        assertEquals(60 * 60_000L, cooling.totalMs)
        assertTrue(cooling.subtitle.contains("Cooling on rack"))

        val completed = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COMPLETED,
                status = TimerStatus.FINISHED
            ),
            base
        )
        assertFalse(completed.isActive)

        val preparation = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.PREPARATION,
                status = TimerStatus.IDLE
            ),
            base
        )
        assertFalse(preparation.isActive)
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
