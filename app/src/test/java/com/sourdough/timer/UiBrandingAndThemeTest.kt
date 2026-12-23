package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.theme.DarkSourdoughColors
import com.sourdough.timer.ui.theme.LightSourdoughColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UiBrandingAndThemeTest {

    @Test
    fun themeModeMappingAndCyclingWorks() {
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromCode(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromCode("invalid"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromCode("system"))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromCode("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromCode("dark"))

        assertEquals(ThemeMode.LIGHT, ThemeMode.SYSTEM.next())
        assertEquals(ThemeMode.DARK, ThemeMode.LIGHT.next())
        assertEquals(ThemeMode.SYSTEM, ThemeMode.DARK.next())

        val mappedDefault = SourdoughDataStore.mapValuesToState()
        assertEquals(ThemeMode.SYSTEM, mappedDefault.themeMode)

        val mappedDark = SourdoughDataStore.mapValuesToState(themeModeCode = "dark")
        assertEquals(ThemeMode.DARK, mappedDark.themeMode)

        val mappedLight = SourdoughDataStore.mapValuesToState(themeModeCode = "light")
        assertEquals(ThemeMode.LIGHT, mappedLight.themeMode)
    }

    @Test
    fun recipeTabIsFirstAndDefault() {
        assertEquals(AppTab.RECIPE, AppTab.entries.first())
        assertEquals(AppTab.TIMER, AppTab.entries[1])

        assertEquals(AppTab.RECIPE, SourdoughState().activeTab)
        assertEquals(AppTab.RECIPE, AppTab.fromCode(null))
        assertEquals(AppTab.RECIPE, AppTab.fromCode("unknown"))
        assertEquals(AppTab.RECIPE, AppTab.fromCode("recipe"))
        assertEquals(AppTab.TIMER, AppTab.fromCode("timer"))

        assertEquals(AppTab.RECIPE, SourdoughDataStore.mapValuesToState().activeTab)
        assertEquals(AppTab.TIMER, SourdoughDataStore.mapValuesToState(activeTabCode = "timer").activeTab)

        val runningOnTimer = SourdoughState(
            activeTab = AppTab.TIMER,
            themeMode = ThemeMode.DARK,
            status = com.sourdough.timer.data.TimerStatus.RUNNING,
            startTimestamp = 123456L,
            checkedIds = setOf(1, 2),
            triggeredIds = setOf(1, 2),
            activeAlertId = 2
        )
        val resetState = runningOnTimer.afterReset()
        assertEquals(AppTab.RECIPE, resetState.activeTab)
        assertEquals(BakeStage.PREPARATION, resetState.bakeStage)
        assertEquals(ThemeMode.DARK, resetState.themeMode)
        assertEquals(com.sourdough.timer.data.TimerStatus.IDLE, resetState.status)
        assertEquals(null, resetState.startTimestamp)
        assertEquals(emptySet<Int>(), resetState.checkedIds)
        assertEquals(null, resetState.activeAlertId)
    }

    @Test
    fun bilingualBrandingAndSubtitleAreUpdated() {
        val en = Strings.forLang(AppLanguage.EN)
        val fr = Strings.forLang(AppLanguage.FR)

        assertEquals("Crumb", en.appTitle)
        assertEquals("Crumb", fr.appTitle)

        assertEquals("Make loaf, not war", en.appSubtitle)
        assertEquals("Make loaf, not war", fr.appSubtitle)
        assertFalse(en.appSubtitle.contains("5h00"))
        assertFalse(en.appSubtitle.contains("7 folds"))
        assertFalse(fr.appSubtitle.contains("5h00"))
        assertFalse(fr.appSubtitle.contains("7 rabats"))

        assertEquals("Open Bake Timer", en.goToTimer)
        assertEquals("Ouvrir le minuteur", fr.goToTimer)
    }

    @Test
    fun lightAndDarkPalettesAreDistinct() {
        assertNotEquals(LightSourdoughColors.background, DarkSourdoughColors.background)
        assertNotEquals(LightSourdoughColors.surface, DarkSourdoughColors.surface)
        assertNotEquals(LightSourdoughColors.text, DarkSourdoughColors.text)
        assertNotEquals(LightSourdoughColors.accent, DarkSourdoughColors.accent)
    }
}
