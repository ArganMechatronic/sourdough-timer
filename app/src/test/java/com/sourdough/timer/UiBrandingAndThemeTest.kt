package com.sourdough.timer

import com.sourdough.timer.BuildConfig
import com.sourdough.timer.alarm.OngoingBakeSummary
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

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

    @Test
    fun uiFilesHaveZeroOutlinedBoxesAndUseHorizontalDividers() {
        val uiDir = File(locateAppMainDir(), "java/com/sourdough/timer/ui")
        val uiFiles = uiDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected UI kotlin files under $uiDir", uiFiles.isNotEmpty())

        val forbidden = listOf(
            "BorderStroke",
            "OutlinedCard",
            "OutlinedButton",
            "OutlinedTextField",
            "OutlinedTextFieldDefaults",
            ".border("
        )
        for (file in uiFiles) {
            val text = file.readText()
            for (token in forbidden) {
                assertFalse(
                    "Forbidden outlined/border token '$token' found in ${file.name}",
                    text.contains(token)
                )
            }
        }

        val dividerRequiredFiles = listOf(
            "screens/TimerScreen.kt",
            "screens/RecipeScreen.kt",
            "screens/StatsScreen.kt",
            "screens/SocialScreen.kt",
            "components/HeaderAndTabs.kt"
        )
        for (rel in dividerRequiredFiles) {
            val f = File(uiDir, rel)
            assertTrue("Expected UI file $rel", f.exists())
            assertTrue(
                "Expected active HorizontalDivider( in $rel",
                f.readText().contains("HorizontalDivider(")
            )
        }
    }

    @Test
    fun shapingWeightDynamicBulkDoneNameResetAndSocialUiContractsPresent() {
        val uiDir = File(locateAppMainDir(), "java/com/sourdough/timer/ui")
        val timerSrc = File(uiDir, "screens/TimerScreen.kt").readText()
        assertTrue(timerSrc.contains("shapingPerLoafReadout"))
        assertTrue(timerSrc.contains("coldProofShapePerLoaf"))
        assertTrue(timerSrc.contains("dynamicBulkLiveTempLabel"))
        assertTrue(timerSrc.contains("dynamicBulkForecastLabel"))
        assertTrue(timerSrc.contains("remember(bake.id, bake.serverUuid)"))
        assertTrue(timerSrc.contains("FamilyActiveBakesSection"))

        val statsSrc = File(uiDir, "screens/StatsScreen.kt").readText()
        assertTrue(statsSrc.contains("statsCadenceTitle"))
        assertTrue(statsSrc.contains("statsWeeklyOutputTitle"))
        assertTrue(statsSrc.contains("statsFermentationTitle"))
        assertTrue(statsSrc.contains("statsColdProofDistTitle"))
        assertTrue(statsSrc.contains("statsSingleVsMultiTitle"))
        assertTrue(statsSrc.contains("statsHydrationSweetSpotTitle"))
        assertTrue(statsSrc.contains("statsOutcomesTitle"))

        val socialSrc = File(uiDir, "screens/SocialScreen.kt").readText()
        assertTrue(socialSrc.contains("signInWithGoogleBtn"))
        assertTrue(socialSrc.contains("leaderboardTitle"))
        assertTrue(socialSrc.contains("familyTitle"))

        assertNotNull(BuildConfig.GOOGLE_WEB_CLIENT_ID)
    }

    @Test
    fun englishIsFallbackDefaultLanguageAcrossAppStateLocaleAndDataStore() {
        // AppLanguage.fromCode: only explicit fr / fr-* / fr_* select FR; everything else falls back to EN
        assertEquals(AppLanguage.FR, AppLanguage.fromCode("fr"))
        assertEquals(AppLanguage.FR, AppLanguage.fromCode("FR"))
        assertEquals(AppLanguage.FR, AppLanguage.fromCode(" fr-FR "))
        assertEquals(AppLanguage.FR, AppLanguage.fromCode("fr_CA"))

        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("EN"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("en-US"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode(""))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("   "))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("es"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("de"))
        assertEquals(AppLanguage.EN, AppLanguage.fromCode("ja"))

        // AppLanguage.fromLocale: FR for French locales, EN fallback for English & unsupported locales
        assertEquals(AppLanguage.FR, AppLanguage.fromLocale(Locale.FRENCH))
        assertEquals(AppLanguage.FR, AppLanguage.fromLocale(Locale.FRANCE))
        assertEquals(AppLanguage.FR, AppLanguage.fromLocale(Locale.CANADA_FRENCH))
        assertEquals(AppLanguage.EN, AppLanguage.fromLocale(Locale.ENGLISH))
        assertEquals(AppLanguage.EN, AppLanguage.fromLocale(Locale.US))
        assertEquals(AppLanguage.EN, AppLanguage.fromLocale(Locale.GERMAN))
        assertEquals(AppLanguage.EN, AppLanguage.fromLocale(Locale.JAPANESE))
        assertEquals(AppLanguage.EN, AppLanguage.fromLocale(Locale("es", "ES")))

        // Default constructors default to EN
        assertEquals(AppLanguage.EN, SourdoughState().lang)
        assertEquals(AppLanguage.EN, SourdoughState(flourGrams = 600).lang)
        assertEquals(
            AppLanguage.EN,
            OngoingBakeSummary(
                isActive = false,
                isRunning = false,
                title = "",
                subtitle = "",
                elapsedMs = 0L,
                totalMs = 0L
            ).lang
        )

        // DataStore mapping uses locale when no preference is stored and falls back to EN
        assertEquals(
            AppLanguage.EN,
            SourdoughDataStore.mapValuesToState(langCode = null, defaultLocale = Locale("es", "ES")).lang
        )
        assertEquals(
            AppLanguage.EN,
            SourdoughDataStore.mapValuesToState(langCode = "  ", defaultLocale = Locale.JAPANESE).lang
        )
        assertEquals(
            AppLanguage.FR,
            SourdoughDataStore.mapValuesToState(langCode = null, defaultLocale = Locale.FRANCE).lang
        )
        // Explicit saved preference overrides locale
        assertEquals(
            AppLanguage.FR,
            SourdoughDataStore.mapValuesToState(langCode = "fr", defaultLocale = Locale.US).lang
        )
        assertEquals(
            AppLanguage.EN,
            SourdoughDataStore.mapValuesToState(langCode = "en", defaultLocale = Locale.FRANCE).lang
        )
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
}
