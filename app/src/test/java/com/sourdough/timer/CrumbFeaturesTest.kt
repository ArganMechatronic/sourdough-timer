package com.sourdough.timer

import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeSessionCodec
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.isTargetValidForBake
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.theme.ChristmasDarkSourdoughColors
import com.sourdough.timer.ui.theme.ChristmasLightSourdoughColors
import com.sourdough.timer.ui.theme.DarkSourdoughColors
import com.sourdough.timer.ui.theme.LightSourdoughColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class CrumbFeaturesTest {

    @Test
    fun stringsXmlHasCrumbAndBrandVectorsHaveSmallerCurvedSlashes() {
        val mainDir = locateAppMainDir()

        // 1. strings.xml app_name is Crumb
        val stringsDoc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(mainDir, "res/values/strings.xml"))
        val stringNodes = stringsDoc.getElementsByTagName("string")
        var appNameValue: String? = null
        for (i in 0 until stringNodes.length) {
            val el = stringNodes.item(i)
            val nameAttr = el.attributes?.getNamedItem("name")?.nodeValue
            if (nameAttr == "app_name") {
                appNameValue = el.textContent
            }
        }
        assertEquals("Crumb", appNameValue)

        // 2. ic_brand_emblem.xml is a standalone boule (no hearth arch) with curved #FAF6F0 slashes
        val emblemFile = File(mainDir, "res/drawable/ic_brand_emblem.xml")
        val emblemXml = emblemFile.readText()
        assertFalse("Brand emblem should not contain hearth arch/oven frame", emblemXml.contains("Hearth arch"))
        val emblemSlashes = extractWhiteSlashPaths(emblemFile)
        assertEquals(2, emblemSlashes.size)
        for (slash in emblemSlashes) {
            assertTrue("Expected curved Bezier arc in emblem slash: $slash", slash.contains("C"))
            val coords = extractCoordinatePairs(slash)
            assertTrue(coords.isNotEmpty())
            val xs = coords.map { it.first }
            val ys = coords.map { it.second }
            assertTrue("Emblem slash x=${xs.min()}..${xs.max()} outside [13.0, 31.2]", xs.min() >= 13.0 && xs.max() <= 31.2)
            assertTrue("Emblem slash y=${ys.min()}..${ys.max()} outside [12.2, 23.8]", ys.min() >= 12.2 && ys.max() <= 23.8)
            // Boule dome height is 36.4 (y=5.8..42.2); compact slash height stays <= 35%
            assertTrue("Emblem slash height too large: ${ys.max() - ys.min()}", ys.max() - ys.min() <= 12.5)
        }

        // 3. Bichrome launcher icon: solid crust-amber background + single cream evenOdd foreground with 2 cutout slashes
        val launcherBg = File(mainDir, "res/drawable/ic_launcher_background.xml").readText()
        assertTrue(launcherBg.contains("#B86B27"))
        assertEquals(1, Regex("""android:fillColor="([^"]+)"""").findAll(launcherBg).map { it.groupValues[1].uppercase() }.toSet().size)

        val launcherFgFile = File(mainDir, "res/drawable/ic_launcher_foreground.xml")
        val launcherFg = launcherFgFile.readText()
        assertTrue("Launcher foreground should use evenOdd negative-space cutouts", launcherFg.contains("evenOdd"))
        val fgColors = Regex("""android:fillColor="([^"]+)"""").findAll(launcherFg).map { it.groupValues[1].uppercase() }.toSet()
        assertEquals(setOf("#FAF6F0"), fgColors)
        val launcherSubpaths = Regex("""M[^Z]+Z""").findAll(launcherFg).map { it.value }.toList()
        assertEquals("Expected boule outer path + 2 negative-space scoring slashes", 3, launcherSubpaths.size)
        for (slash in launcherSubpaths.drop(1)) {
            assertTrue("Expected curved Bezier arc in launcher slash: $slash", slash.contains("C"))
            val coords = extractCoordinatePairs(slash)
            assertTrue(coords.isNotEmpty())
            val xs = coords.map { it.first }
            val ys = coords.map { it.second }
            assertTrue("Launcher slash x=${xs.min()}..${xs.max()} outside [39.5, 64.0]", xs.min() >= 39.5 && xs.max() <= 64.0)
            assertTrue("Launcher slash y=${ys.min()}..${ys.max()} outside [38.0, 54.5]", ys.min() >= 38.0 && ys.max() <= 54.5)
            assertTrue("Launcher slash height too large: ${ys.max() - ys.min()}", ys.max() - ys.min() <= 16.0)
        }
        val adaptiveIcon = File(mainDir, "res/mipmap-anydpi-v26/ic_launcher.xml").readText()
        assertTrue("Adaptive icon should include monochrome layer for themed icons", adaptiveIcon.contains("<monochrome"))

        // 4. AppHeader centers standalone emblem directly without title, subtitle, or boxed gear
        val headerSrc = File(mainDir, "java/com/sourdough/timer/ui/components/HeaderAndTabs.kt").readText()
        val appHeaderBody = headerSrc.substringAfter("fun AppHeader(").substringBefore("if (showSettingsDialog)")
        assertTrue(appHeaderBody.contains("Alignment.Center"))
        assertTrue(appHeaderBody.contains("Alignment.CenterEnd"))
        assertTrue(appHeaderBody.contains("ic_brand_emblem"))
        assertTrue(appHeaderBody.contains("IconButton("))
        assertFalse(appHeaderBody.contains("Surface("))
        assertFalse(appHeaderBody.contains("appSubtitle"))
        assertFalse(appHeaderBody.contains("accentSoft"))
        assertFalse(appHeaderBody.contains("Text("))
    }

    @Test
    fun stageNamingUsesShapingToBannetonWithNoBallOrParentheticalsOnDefaultCopy() {
        val en = Strings.forLang(AppLanguage.EN)
        val fr = Strings.forLang(AppLanguage.FR)

        assertEquals("Shaping", en.stageShape1Short)
        assertEquals("Banneton", en.stageShape2Short)
        assertEquals("Shaping", en.firstShapingTitle)
        assertEquals("Banneton", en.secondShapingTitle)

        assertEquals("Façonnage", fr.stageShape1Short)
        assertEquals("Banneton", fr.stageShape2Short)
        assertEquals("Façonnage", fr.firstShapingTitle)
        assertEquals("Banneton", fr.secondShapingTitle)

        for (tr in listOf(en, fr)) {
            val defaultStrings = listOf(
                tr.appTitle,
                tr.stagePrepShort,
                tr.stageBulkShort,
                tr.stageShape1Short,
                tr.stageShape2Short,
                tr.stageFridgeShort,
                tr.stageBakeShort,
                tr.stageCoolShort,
                tr.stageDoneShort,
                tr.firstShapingTitle,
                tr.secondShapingTitle,
                tr.coldProofTitle,
                tr.bakingTitle,
                tr.coolingTitle,
                tr.proceedFirstShapingBtn,
                tr.proceedSecondShapingBtn,
                tr.putInFridgeBtn,
                tr.startBakingBtn,
                tr.btnRestart,
                tr.remainingLabel,
                tr.remainingGenericLabel("5h"),
                tr.ingredientsTitle,
                tr.expectedFinishSub,
                tr.coldProofStatusOptimal,
                tr.secondShapingStep2,
                tr.ongoingFirstShapingSubtitle("14:00"),
                tr.ongoingSecondShapingSubtitle,
                tr.ongoingOvenPhaseSubtitle("1. Closed", 260, "15:00"),
                tr.alertFirstShapingSub(20, "14:00")
            )
            for (s in defaultStrings) {
                assertFalse("Unexpected 'Ball' in '$s'", s.contains("Ball", ignoreCase = true))
                assertFalse("Unexpected 'Boule' in '$s'", s.contains("Boule", ignoreCase = true))
                assertFalse("Unexpected '(' in '$s'", s.contains("("))
                assertFalse("Unexpected ')' in '$s'", s.contains(")"))
            }
        }
    }

    @Test
    fun ringtoneAndServerUrlPersistAcrossResetDataStoreAndCodecCompatibility() {
        val original = SourdoughState(
            lang = AppLanguage.EN,
            flourGrams = 750,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            status = TimerStatus.RUNNING,
            startTimestamp = 1_700_000_000_000L,
            alarmRingtoneUri = "content://media/internal/audio/media/42",
            alarmRingtoneTitle = "Boulangerie Chime",
            serverBaseUrl = "http://192.168.1.25:8765"
        ).updateActiveBake {
            it.copy(
                serverUuid = "old-bake-uuid-1",
                syncStatus = BakeSyncStatus.SYNCED,
                lastSyncError = null
            )
        }

        val afterReset = original.afterReset()
        assertEquals("content://media/internal/audio/media/42", afterReset.alarmRingtoneUri)
        assertEquals("Boulangerie Chime", afterReset.alarmRingtoneTitle)
        assertEquals("http://192.168.1.25:8765", afterReset.serverBaseUrl)
        assertEquals(BakeStage.PREPARATION, afterReset.bakeStage)
        assertEquals(BakeSyncStatus.IDLE, afterReset.activeBake.syncStatus)
        assertTrue(afterReset.activeBake.serverUuid.isNotBlank())
        assertNotEquals("old-bake-uuid-1", afterReset.activeBake.serverUuid)

        val mapped = SourdoughDataStore.mapValuesToState(
            alarmRingtoneUri = "content://settings/system/alarm_alert",
            alarmRingtoneTitle = "Morning Bell",
            serverBaseUrl = "192.168.1.99:8765/"
        )
        assertEquals("content://settings/system/alarm_alert", mapped.alarmRingtoneUri)
        assertEquals("Morning Bell", mapped.alarmRingtoneTitle)
        assertEquals("http://192.168.1.99:8765", mapped.serverBaseUrl)

        val blankRingtoneMapped = SourdoughDataStore.mapValuesToState(
            alarmRingtoneUri = "   ",
            alarmRingtoneTitle = ""
        )
        assertNull(blankRingtoneMapped.alarmRingtoneUri)
        assertNull(blankRingtoneMapped.alarmRingtoneTitle)

        // Legacy 17-field BakeSessionCodec line decodes cleanly with default sync fields
        val legacy17Line = listOf(
            "bake-legacy",
            "0",
            "Heritage Loaf",
            "1700000000000",
            "600",
            "1",
            "cold_proof",
            "closed",
            "1700001000000",
            "18000000",
            "flour,salt",
            "running",
            "1700001000000",
            "0",
            "1,2",
            "1,2",
            "0"
        ).joinToString("\t")

        val decodedLegacy = BakeSessionCodec.decode(legacy17Line)
        assertEquals(1, decodedLegacy.size)
        val legacyBake = decodedLegacy.first()
        assertEquals("bake-legacy", legacyBake.id)
        assertEquals("Heritage Loaf", legacyBake.name)
        assertEquals(BakeStage.COLD_PROOF, legacyBake.bakeStage)
        assertEquals("", legacyBake.serverUuid)
        assertEquals(BakeSyncStatus.IDLE, legacyBake.syncStatus)
        assertNull(legacyBake.lastSyncError)

        // 20-field encode/decode round-trip preserves sync metadata
        val v20Bake = legacyBake.copy(
            serverUuid = "srv-uuid-20",
            syncStatus = BakeSyncStatus.FAILED,
            lastSyncError = "Offline\tRetry,soon"
        )
        val encoded20 = BakeSessionCodec.encode(listOf(v20Bake))
        assertEquals(20, encoded20.split("\t").size)
        val decoded20 = BakeSessionCodec.decode(encoded20).first()
        assertEquals("srv-uuid-20", decoded20.serverUuid)
        assertEquals(BakeSyncStatus.FAILED, decoded20.syncStatus)
        assertEquals("Offline\tRetry,soon", decoded20.lastSyncError)
    }

    @Test
    fun ongoingBakeSummaryPrioritizesOvertimeThenSelectedActiveBakeThenNextFinishing() {
        val t0 = 1_700_000_000_000L
        val timings500 = ScalingCalculator.timings(500, 1)

        val fridgeBake = BakeSession(
            id = "bake-fridge",
            slot = 0,
            name = "Fridge Loaf",
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = t0 - 5 * 3_600_000L,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 5 * 3_600_000L
        )
        val runningOvenBake = BakeSession(
            id = "bake-oven",
            slot = 1,
            name = "Oven Loaf",
            flourGrams = 500,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 10 * 60_000L
        )
        val prepBake = BakeSession(
            id = "bake-prep",
            slot = 2,
            name = "Prep Loaf",
            bakeStage = BakeStage.PREPARATION,
            status = TimerStatus.IDLE
        )

        // 1. Selected active bake (fridgeBake) wins over another active bake when no oven overtime exists
        val selectedActiveState = SourdoughState(
            lang = AppLanguage.EN,
            bakes = listOf(fridgeBake, runningOvenBake, prepBake),
            activeBakeId = "bake-fridge"
        )
        val selectedSummary = buildOngoingBakeSummary(selectedActiveState, t0)
        assertEquals("bake-fridge", selectedSummary.bakeId)
        assertTrue(selectedSummary.title.contains("Fridge Loaf"))
        assertTrue(selectedSummary.title.contains("+1 active"))

        // 2. Inactive selected bake (prepBake) falls back to next-finishing active bake (runningOvenBake)
        val inactiveSelectedState = selectedActiveState.copy(activeBakeId = "bake-prep")
        val fallbackSummary = buildOngoingBakeSummary(inactiveSelectedState, t0)
        assertEquals("bake-oven", fallbackSummary.bakeId)
        assertTrue(fallbackSummary.title.contains("Oven Loaf"))

        // 3. Unconfirmed finished baking (oven overtime) overrides even a selected active bake
        val overtimeOvenBake = runningOvenBake.copy(
            status = TimerStatus.FINISHED,
            startTimestamp = t0 - timings500.totalBakingDurationMs - 120_000L
        )
        val overtimeState = SourdoughState(
            lang = AppLanguage.EN,
            bakes = listOf(fridgeBake, overtimeOvenBake),
            activeBakeId = "bake-fridge"
        )
        val overtimeSummary = buildOngoingBakeSummary(overtimeState, t0)
        assertEquals("bake-oven", overtimeSummary.bakeId)
        assertFalse(overtimeSummary.isCountdown)
        assertEquals(120_000L, overtimeSummary.timerDisplayMs)
    }

    @Test
    fun ongoingBakeSummaryTimerDisplayMsAndCountdownAcrossAllSixActiveStages() {
        val t0 = 1_700_000_000_000L
        val tm = ScalingCalculator.timings(500, 1)

        // 1. BULK_FERMENTATION: countdown to next fold (+43m fold 1 at 15m elapsed -> 28m remaining)
        val bulk = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 - 15 * 60_000L
            ),
            t0
        )
        assertTrue(bulk.isActive)
        assertTrue(bulk.isCountdown)
        assertEquals(28 * 60_000L, bulk.timerDisplayMs)
        assertEquals("Bulk", bulk.stageName)

        // 2. FIRST_SHAPING: countdown to end of 20m bench rest
        val shape1 = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.FIRST_SHAPING,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 - 6 * 60_000L
            ),
            t0
        )
        assertTrue(shape1.isActive)
        assertTrue(shape1.isCountdown)
        assertEquals(14 * 60_000L, shape1.timerDisplayMs)
        assertEquals("Shaping", shape1.stageName)

        // 3. COLD_PROOF (IDLE / in Banneton before entering fridge): untimed active stage
        val bannetonIdle = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = null,
                status = TimerStatus.IDLE
            ),
            t0
        )
        assertTrue(bannetonIdle.isActive)
        assertFalse(bannetonIdle.isRunning)
        assertFalse(bannetonIdle.isCountdown)
        assertEquals(0L, bannetonIdle.timerDisplayMs)
        assertEquals(0L, bannetonIdle.totalMs)
        assertEquals("Banneton", bannetonIdle.stageName)
        assertEquals(BakeStage.COLD_PROOF, BakeStage.fromCode("second_shaping"))

        // 4. COLD_PROOF: count-up chronometer
        val coldProof = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = t0 - 4 * 3_600_000L,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 - 4 * 3_600_000L
            ),
            t0
        )
        assertTrue(coldProof.isActive)
        assertTrue(coldProof.usesChronometer)
        assertFalse(coldProof.isCountdown)
        assertEquals(4 * 3_600_000L, coldProof.timerDisplayMs)

        // 5. BAKING: phase-scoped countdown (e.g. 25m elapsed -> 5m into 20m OPEN phase -> 15m left)
        val bakingOpen = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.BAKING,
                ovenPhase = OvenPhase.CLOSED,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 - 25 * 60_000L
            ),
            t0
        )
        assertTrue(bakingOpen.isActive)
        assertTrue(bakingOpen.isCountdown)
        assertEquals(15 * 60_000L, bakingOpen.timerDisplayMs)
        assertEquals(tm.totalBakingDurationMs, bakingOpen.totalMs)

        // 6. COMPLETED (merged Cool + Done): countdown to end of 60m wire-rack cooling
        val cooling = buildOngoingBakeSummary(
            SourdoughState(
                lang = AppLanguage.EN,
                bakeStage = BakeStage.COMPLETED,
                status = TimerStatus.RUNNING,
                startTimestamp = t0 - 18 * 60_000L
            ),
            t0
        )
        assertTrue(cooling.isActive)
        assertTrue(cooling.isCountdown)
        assertEquals(42 * 60_000L, cooling.timerDisplayMs)
    }

    @Test
    fun autolyseOptionalTimerWorkflowAndOngoingSummary() {
        val t0 = 1_700_000_000_000L
        val prepIdle = BakeSession(
            id = "bake-prep",
            slot = 0,
            bakeStage = BakeStage.PREPARATION,
            status = TimerStatus.IDLE
        )
        val prepRunning = prepIdle.copy(
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 7 * 60_000L
        )
        val bulkBake = prepIdle.copy(bakeStage = BakeStage.BULK_FERMENTATION)

        assertEquals(20 * 60_000L, activeStageDurationMs(prepIdle))
        assertFalse(prepIdle.isInProgress())
        assertTrue(prepRunning.isInProgress())

        val resolved = resolveAlarmTarget(BakeAlarmTarget.TARGET_ID_AUTOLYSE, prepRunning)
        assertEquals(BakeAlarmTarget.AutolyseTarget(20), resolved)
        assertTrue(isTargetValidForBake(resolved!!, prepRunning))
        assertFalse(isTargetValidForBake(resolved, bulkBake))

        val idleSummary = buildOngoingBakeSummary(
            SourdoughState(lang = AppLanguage.EN, bakes = listOf(prepIdle), activeBakeId = prepIdle.id),
            t0
        )
        assertFalse(idleSummary.isActive)

        val runningSummary = buildOngoingBakeSummary(
            SourdoughState(lang = AppLanguage.EN, bakes = listOf(prepRunning), activeBakeId = prepRunning.id),
            t0
        )
        assertTrue(runningSummary.isActive)
        assertTrue(runningSummary.isRunning)
        assertTrue(runningSummary.isCountdown)
        assertEquals(13 * 60_000L, runningSummary.timerDisplayMs)
        assertEquals(20 * 60_000L, runningSummary.totalMs)

        for (lang in listOf(AppLanguage.EN, AppLanguage.FR)) {
            val tr = Strings.forLang(lang)
            for (copy in listOf(tr.autolyseTitle, tr.autolyseOptionalTag, tr.autolyseDoneLabel)) {
                assertFalse("Unexpected '(' in '$copy'", copy.contains("("))
                assertFalse("Unexpected ')' in '$copy'", copy.contains(")"))
            }
        }
    }

    @Test
    fun mascotAndMinimalistLayoutWiredInUi() {
        val mainDir = locateAppMainDir()
        val timerSrc = File(mainDir, "java/com/sourdough/timer/ui/screens/TimerScreen.kt").readText()
        assertTrue("TimerScreen should render CrumbStageMascot", timerSrc.contains("CrumbStageMascot("))

        val stepperBody = timerSrc.substringAfter("private fun BakeStageStepper(")
            .substringBefore("private fun HeroTimerCard(")
        assertFalse("BakeStageStepper should not be wrapped in an outer Surface box", stepperBody.contains("Surface("))
        assertFalse("BakeStageStepper items should not draw tinted container boxes", stepperBody.contains("containerBg"))

        val scheduleBody = timerSrc.substringAfter("private fun ScheduleCard(")
            .substringBefore("private fun MilestoneRow(")
        assertFalse("ScheduleCard should not be wrapped in an outer Surface box", scheduleBody.contains("Surface("))

        val mascotSrc = File(mainDir, "java/com/sourdough/timer/ui/components/CrumbMascot.kt").readText()
        for (stage in BakeStage.entries) {
            assertTrue("CrumbMascot should handle ${stage.name}", mascotSrc.contains("BakeStage.${stage.name}"))
        }
    }

    @Test
    fun christmasModeIconResourcesStateAndThemeWorkCorrectly() {
        val mainDir = locateAppMainDir()

        // 1. Brand emblem & launcher foreground Christmas icons have crimson Santa hat + cream trim
        val emblemXmas = File(mainDir, "res/drawable/ic_brand_emblem_christmas.xml").readText()
        assertTrue(emblemXmas.contains("#C83232"))
        assertTrue(emblemXmas.contains("#FAF6F0"))

        val launcherXmasBg = File(mainDir, "res/drawable/ic_launcher_background_christmas.xml").readText()
        assertTrue(launcherXmasBg.contains("#C83232"))
        val launcherXmasFg = File(mainDir, "res/drawable/ic_launcher_foreground_christmas.xml").readText()
        assertEquals(
            setOf("#FAF6F0"),
            Regex("""android:fillColor="([^"]+)"""").findAll(launcherXmasFg).map { it.groupValues[1].uppercase() }.toSet()
        )
        assertTrue(launcherXmasFg.contains("evenOdd"))

        // 2. AndroidManifest exposes both default and Christmas launcher aliases
        val manifest = File(mainDir, "AndroidManifest.xml").readText()
        assertTrue(manifest.contains(".MainActivityDefault"))
        assertTrue(manifest.contains(".MainActivityChristmas"))
        assertTrue(manifest.contains("@mipmap/ic_launcher_christmas"))

        // 3. AppHeader swaps to Christmas emblem while remaining box-free and text-free
        val headerSrc = File(mainDir, "java/com/sourdough/timer/ui/components/HeaderAndTabs.kt").readText()
        val appHeaderBody = headerSrc.substringAfter("fun AppHeader(").substringBefore("if (showSettingsDialog)")
        assertTrue(appHeaderBody.contains("ic_brand_emblem_christmas"))

        // 4. DataStore mapping & reset preserve christmasMode
        val mappedOn = SourdoughDataStore.mapValuesToState(christmasMode = true)
        assertTrue(mappedOn.christmasMode)
        assertTrue(mappedOn.afterReset().christmasMode)

        val mappedDefault = SourdoughDataStore.mapValuesToState()
        assertFalse(mappedDefault.christmasMode)

        // 5. Christmas palettes use distinct festive accents
        assertNotEquals(LightSourdoughColors.accent, ChristmasLightSourdoughColors.accent)
        assertNotEquals(DarkSourdoughColors.accent, ChristmasDarkSourdoughColors.accent)
    }

    @Test
    fun photoStorageHelperDoesNotAbortOnInJustDecodeBoundsNullReturn() {
        val mainDir = locateAppMainDir()
        val photoHelperSrc = File(mainDir, "java/com/sourdough/timer/ui/PhotoStorageHelper.kt").readText()
        // BitmapFactory.decodeStream with inJustDecodeBounds=true always returns null;
        // must not chain `?: return@withContext null` directly onto its `.use { decodeStream(...) }` block.
        assertFalse(
            "PhotoStorageHelper must not return null directly from inJustDecodeBounds decodeStream",
            Regex("""decodeStream\([^)]*boundsOpts\)\s*\}\s*\?:\s*return""").containsMatchIn(photoHelperSrc)
        )
        assertTrue(
            "PhotoStorageHelper should include Android P+ ImageDecoder fallback for HEIF/Ultra-HDR",
            photoHelperSrc.contains("ImageDecoder.decodeBitmap")
        )
    }

    private fun extractWhiteSlashPaths(vectorFile: File): List<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(vectorFile)
        val paths = doc.getElementsByTagName("path")
        val result = mutableListOf<String>()
        for (i in 0 until paths.length) {
            val attrs = paths.item(i).attributes ?: continue
            val fill = attrs.getNamedItem("android:fillColor")?.nodeValue
            val pathData = attrs.getNamedItem("android:pathData")?.nodeValue
            if (fill.equals("#FAF6F0", ignoreCase = true) && !pathData.isNullOrBlank()) {
                result += pathData
            }
        }
        return result
    }

    private fun extractCoordinatePairs(pathData: String): List<Pair<Double, Double>> {
        val regex = Regex("""(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)""")
        return regex.findAll(pathData).map { match ->
            match.groupValues[1].toDouble() to match.groupValues[2].toDouble()
        }.toList()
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
