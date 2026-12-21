package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.RECIPE_INGREDIENTS
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimerLogicTest {

    @Test
    fun fermentationStepsCoverFullFiveHours() {
        assertEquals(8, FERMENTATION_STEPS.size)
        assertEquals(40, FERMENTATION_STEPS.first().minutes)
        assertEquals(300, FERMENTATION_STEPS.last().minutes)
        assertEquals(TOTAL_MS, FERMENTATION_STEPS.last().offsetMs)
    }

    @Test
    fun elapsedAndNextStepComputedFromWallClock() {
        val start = 1_700_000_000_000L
        val state = SourdoughState(
            status = TimerStatus.RUNNING,
            startTimestamp = start
        )

        // At +39m59s, next step is still step 1 (+40m)
        val beforeStep1 = start + 39 * 60_000L + 59_000L
        assertEquals(39 * 60_000L + 59_000L, state.elapsedMs(beforeStep1))
        assertEquals(1, state.nextPendingStep(beforeStep1)?.id)

        // At +40m00s, next step advances to step 2 (+80m)
        val atStep1 = start + 40 * 60_000L
        assertEquals(2, state.nextPendingStep(atStep1)?.id)

        // After 5h, no pending step remains
        val afterEnd = start + TOTAL_MS + 1_000L
        assertNull(state.nextPendingStep(afterEnd))
    }

    @Test
    fun timeFormattingMatchesExpectedOutput() {
        assertEquals("40:00", TimeFormatting.formatMMSS(40 * 60_000L))
        assertEquals("00:01", TimeFormatting.formatMMSS(100L))
        assertEquals("1:05:00", TimeFormatting.formatMMSS(65 * 60_000L))
        assertEquals("0h 00m 00s", TimeFormatting.formatHMS(0L))
        assertEquals("5h 00m 00s", TimeFormatting.formatHMS(TOTAL_MS))
    }

    @Test
    fun recipeIngredientsScaleForTwoLoaves() {
        val flour = RECIPE_INGREDIENTS.first { it.id == "flour" }
        val water = RECIPE_INGREDIENTS.first { it.id == "water" }
        val salt = RECIPE_INGREDIENTS.first { it.id == "salt" }
        val starter = RECIPE_INGREDIENTS.first { it.id == "starter" }

        assertEquals("500g flour", flour.title(1, AppLanguage.EN))
        assertEquals("1000g flour", flour.title(2, AppLanguage.EN))
        assertEquals("700 à 740g d'eau", water.title(2, AppLanguage.FR))
        assertEquals("22g salt", salt.title(2, AppLanguage.EN))
        assertEquals("200g de levain actif", starter.title(2, AppLanguage.FR))
    }
}
