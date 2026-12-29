package com.sourdough.timer

import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.BakeWorkflowTransitions
import com.sourdough.timer.data.FINAL_BULK_STEP_ID
import com.sourdough.timer.data.FamilyBakeActionRequest
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.IngredientSkus
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.SeedType
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.i18n.CrumbExtraStrings
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.BakeSessionTransitions
import com.sourdough.timer.ui.StatsUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.BufferedInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.xml.parsers.DocumentBuilderFactory

class StatsAndUiContractTest {

    @Test
    fun crumbExtraStringsAreBilingualAndAppStringsUnderJvmConstructorLimit() {
        val maxAppStringsParams = AppStrings::class.java.constructors.maxOf { it.parameterCount }
        assertTrue(
            "AppStrings constructor must stay under JVM 255-arg limit (was $maxAppStringsParams)",
            maxAppStringsParams < 255
        )

        val en = Strings.forLang(AppLanguage.EN)
        val fr = Strings.forLang(AppLanguage.FR)

        for ((lang, extra) in listOf(AppLanguage.EN to en.extras, AppLanguage.FR to fr.extras)) {
            val stringProps = CrumbExtraStrings::class.java.declaredFields
                .filter { it.type == String::class.java }
            assertTrue(stringProps.isNotEmpty())
            for (field in stringProps) {
                field.isAccessible = true
                val value = field.get(extra) as? String
                assertNotNull("Missing ${field.name} for $lang", value)
                assertTrue("Blank ${field.name} for $lang", !value.isNullOrBlank())
            }
        }

        assertEquals("Stats", en.extras.statsTitle)
        assertEquals("Statistiques", fr.extras.statsTitle)
        assertEquals("Classic", en.extras.presetClassic)
        assertEquals("Campagne", fr.extras.presetClassic)
        assertEquals("Loaf photo", en.extras.loafPhotoLabel)
        assertEquals("Photo du pain", fr.extras.loafPhotoLabel)
        assertTrue(en.extras.seedSoakerTip.contains("1:1"))
        assertTrue(fr.extras.seedSoakerTip.contains("1:1"))
    }

    @Test
    fun androidManifestOmitsCameraPermissionAndConfiguresFileProvider() {
        val mainDir = locateAppMainDir()
        val manifestFile = File(mainDir, "AndroidManifest.xml")
        val manifestText = manifestFile.readText()
        assertFalse(
            "AndroidManifest.xml must NOT declare android.permission.CAMERA when delegating to TakePicture",
            manifestText.contains("android.permission.CAMERA")
        )

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
        val providers = doc.getElementsByTagName("provider")
        var foundFileProvider = false
        for (i in 0 until providers.length) {
            val attrs = providers.item(i).attributes ?: continue
            val name = attrs.getNamedItem("android:name")?.nodeValue
            val auth = attrs.getNamedItem("android:authorities")?.nodeValue
            if (name == "androidx.core.content.FileProvider" && auth == "\${applicationId}.fileprovider") {
                foundFileProvider = true
            }
        }
        assertTrue("Expected FileProvider with \${applicationId}.fileprovider", foundFileProvider)
        assertTrue(manifestText.contains("@xml/file_paths"))

        val filePathsFile = File(mainDir, "res/xml/file_paths.xml")
        assertTrue("Expected res/xml/file_paths.xml to exist", filePathsFile.exists())
        val filePathsXml = filePathsFile.readText()
        assertTrue(filePathsXml.contains("bake_photos/"))
    }

    @Test
    fun appHeaderAndMainActivityPreserveUiTestSeams() {
        val mainDir = locateAppMainDir()
        val headerSrc = File(mainDir, "java/com/sourdough/timer/ui/components/HeaderAndTabs.kt").readText()
        val appHeaderBody = headerSrc.substringAfter("fun AppHeader(").substringBefore("if (showSettingsDialog)")
        assertTrue(appHeaderBody.contains("Alignment.CenterStart"))
        assertTrue(appHeaderBody.contains("Icons.Rounded.BarChart"))
        assertTrue(appHeaderBody.contains("strings.extras.statsTitle"))
        assertTrue(appHeaderBody.contains("Alignment.Center"))
        assertTrue(appHeaderBody.contains("Alignment.CenterEnd"))
        assertTrue(appHeaderBody.contains("IconButton("))
        assertFalse(appHeaderBody.contains("Surface("))
        assertFalse(appHeaderBody.contains("appSubtitle"))
        assertFalse(appHeaderBody.contains("accentSoft"))
        assertFalse(appHeaderBody.contains("Text("))

        val mainActivitySrc = File(mainDir, "java/com/sourdough/timer/ui/MainActivity.kt").readText()
        assertTrue(mainActivitySrc.contains("BackHandler(enabled = showStatsScreen)"))
        assertTrue(mainActivitySrc.contains("StatsScreen("))
        assertFalse(mainActivitySrc.contains("ExpectedFinishCallout"))
        assertFalse(mainActivitySrc.contains("SegmentedTabs"))

        val statsScreenSrc = File(mainDir, "java/com/sourdough/timer/ui/screens/StatsScreen.kt").readText()
        assertTrue(statsScreenSrc.contains("coerceAtLeast(1)"))
        assertTrue(statsScreenSrc.contains("totalMixGrams <= 0.0"))
        assertTrue(statsScreenSrc.contains("runCatching"))

        val photoHelperSrc = File(mainDir, "java/com/sourdough/timer/ui/PhotoStorageHelper.kt").readText()
        assertTrue(photoHelperSrc.contains("inJustDecodeBounds = true"))
        assertTrue(photoHelperSrc.contains("ExifInterface"))
        assertTrue(photoHelperSrc.contains("1600"))
    }

    @Test
    fun stageTransitionsSnapshotCompletedFoldsAndPerStageActualMinutes() {
        val t0 = 1_700_000_000_000L

        // 1. Preparation (autolyse ran 22 min) -> Bulk Fermentation
        val prepBake = BakeSession(
            id = "bake-1",
            bakeStage = BakeStage.PREPARATION,
            status = TimerStatus.FINISHED,
            startTimestamp = t0 - 20 * 60_000L,
            pausedElapsedMs = 20 * 60_000L
        )
        val bulkBake = BakeSessionTransitions.toBulkFermentation(prepBake, t0)
        assertEquals(BakeStage.BULK_FERMENTATION, bulkBake.bakeStage)
        assertEquals(20, bulkBake.autolyseActualMinutes)
        assertEquals(20 * 60_000L, bulkBake.accumulatedPrepMs)

        // 2. Bulk Fermentation (4 folds checked + final step 7 checked, ran 295 min) -> First Shaping
        val runningBulk = bulkBake.copy(
            status = TimerStatus.RUNNING,
            startTimestamp = t0,
            checkedIds = setOf(1, 2, 3, 5, FINAL_BULK_STEP_ID)
        )
        val tAfterBulk = t0 + 295 * 60_000L
        val shapingBake = BakeSessionTransitions.toFirstShaping(runningBulk, tAfterBulk)
        assertEquals(BakeStage.FIRST_SHAPING, shapingBake.bakeStage)
        assertEquals(4, shapingBake.completedFoldCount) // excludes step 7
        assertEquals(295, shapingBake.bulkActualMinutes)
        assertEquals(20, shapingBake.autolyseActualMinutes)
        assertTrue(shapingBake.checkedIds.isEmpty())

        // 3. First Shaping -> Cold Proof -> Baking (14h = 840m in fridge)
        val coldProofStart = tAfterBulk + 20 * 60_000L
        val coldProofBake = BakeSessionTransitions.toColdProof(
            shapingBake.copy(status = TimerStatus.RUNNING, startTimestamp = tAfterBulk),
            coldProofStart
        ).copy(
            fridgeStartTimestamp = coldProofStart,
            status = TimerStatus.RUNNING,
            startTimestamp = coldProofStart
        )
        val tAfterFridge = coldProofStart + 840 * 60_000L
        val bakingBake = BakeSessionTransitions.toBaking(coldProofBake, tAfterFridge)
        assertEquals(BakeStage.BAKING, bakingBake.bakeStage)
        assertEquals(840, bakingBake.coldProofActualMinutes)

        // 4a. Baking (ran 48m) -> Cooling
        val tAfterBake = tAfterFridge + 48 * 60_000L
        val coolingBake = BakeSessionTransitions.toCooling(
            bakingBake.copy(status = TimerStatus.RUNNING, startTimestamp = tAfterFridge),
            tAfterBake
        )
        assertEquals(BakeStage.COMPLETED, coolingBake.bakeStage)
        assertEquals(TimerStatus.RUNNING, coolingBake.status)
        assertEquals(48, coolingBake.bakeActualMinutes)

        // 4b. Cooling (ran 55m) -> Finished
        val tAfterCool = tAfterBake + 55 * 60_000L
        val finishedFromCooling = BakeSessionTransitions.toFinished(coolingBake, tAfterCool)
        assertEquals(BakeStage.COMPLETED, finishedFromCooling.bakeStage)
        assertEquals(TimerStatus.FINISHED, finishedFromCooling.status)
        assertEquals(48, finishedFromCooling.bakeActualMinutes)
        assertEquals(55, finishedFromCooling.coolingActualMinutes)

        // 4c. Direct finish from BAKING also snapshots bakeActualMinutes
        val finishedFromBaking = BakeSessionTransitions.toFinished(
            bakingBake.copy(status = TimerStatus.RUNNING, startTimestamp = tAfterFridge),
            tAfterFridge + 50 * 60_000L
        )
        assertEquals(BakeStage.COMPLETED, finishedFromBaking.bakeStage)
        assertEquals(50, finishedFromBaking.bakeActualMinutes)
    }

    @Test
    fun flourMixAndPhotoTransitionsRespectLockAndResetPhotoSynced() {
        val unlocked = BakeSession(
            id = "bake-1",
            bakeStage = BakeStage.PREPARATION,
            status = TimerStatus.IDLE,
            flourMix = FlourMixConfig.DEFAULT
        )

        val seeded = BakeSessionTransitions.selectFlourMixPreset(unlocked, FlourMixPreset.SEEDED_MULTIGRAIN)
        assertEquals(FlourMixPreset.SEEDED_MULTIGRAIN.id, seeded.flourMix.presetId)
        assertEquals(80.0, seeded.flourMix.hydrationPct, 1e-6)

        val customFlour = BakeSessionTransitions.adjustFlourPct(seeded, FlourAdjustTarget.RYE, 5)
        assertEquals(FlourMixConfig.CUSTOM_PRESET_ID, customFlour.flourMix.presetId)
        assertEquals(15, customFlour.flourMix.ryePct)

        val customSeed = BakeSessionTransitions.adjustSeedPct(customFlour, SeedType.CHIA, 2)
        assertEquals(2, customSeed.flourMix.seedPct(IngredientSkus.SEED_CHIA))

        val customHydration = BakeSessionTransitions.adjustHydrationPct(customSeed, 1.5)
        assertTrue(customHydration.flourMix.hydrationCustomized)

        // Locked bake ignores flour/seed/hydration edits
        val locked = customHydration.copy(bakeStage = BakeStage.BULK_FERMENTATION, status = TimerStatus.RUNNING)
        assertEquals(locked, BakeSessionTransitions.selectFlourMixPreset(locked, FlourMixPreset.CLASSIC_COUNTRY))
        assertEquals(locked, BakeSessionTransitions.adjustFlourPct(locked, FlourAdjustTarget.RYE, -5))
        assertEquals(locked, BakeSessionTransitions.adjustSeedPct(locked, SeedType.CHIA, -2))
        assertEquals(locked, BakeSessionTransitions.adjustHydrationPct(locked, -1.0))

        // Photo attach resets photoSynced = false even on previously synced bake; clear wipes both
        val syncedWithPhoto = unlocked.copy(localPhotoPath = "/tmp/old.jpg", photoSynced = true)
        val replaced = BakeSessionTransitions.attachLoafPhoto(syncedWithPhoto, "/tmp/new.jpg")
        assertEquals("/tmp/new.jpg", replaced.localPhotoPath)
        assertFalse(replaced.photoSynced)

        val cleared = BakeSessionTransitions.clearLoafPhoto(replaced)
        assertNull(cleared.localPhotoPath)
        assertFalse(cleared.photoSynced)
    }

    @Test
    fun photoSyncPartialFailureSetsFailedStatusAndPreservesUnsyncedPhotoFlag() = runBlocking {
        var failPhotoUpload = true
        val sampleJpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)

        val server = SimpleHttpTestServer { method, path ->
            when {
                method == "PUT" && path == "/api/v1/bakes/uuid-sync-photo-1" -> {
                    200 to """
                        {
                          "id": 1,
                          "bake_uuid": "uuid-sync-photo-1",
                          "bread_cooked": "Country Sourdough • 500g",
                          "date": "2026-12-23T09:00:00Z",
                          "weight_grams": 971,
                          "prep_time_minutes": 400,
                          "loaf_count": 1,
                          "flour_grams": 500,
                          "slot": 0,
                          "bake_stage": "completed",
                          "oven_phase": "upside_down",
                          "timer_status": "finished",
                          "accumulated_prep_ms": 24000000,
                          "checked_steps": [],
                          "checked_ingredients": ["flour"],
                          "notes": "",
                          "created_at": "2026-12-23T09:00:00Z",
                          "updated_at": "2026-12-23T09:00:00Z"
                        }
                    """.trimIndent()
                }
                method == "POST" && path == "/api/v1/bakes/uuid-sync-photo-1/photo" -> {
                    if (failPhotoUpload) {
                        500 to """{"error":"Disk full during photo save"}"""
                    } else {
                        201 to """
                            {
                              "id": 7,
                              "photo_uuid": "photo-uuid-7",
                              "bake_uuid": "uuid-sync-photo-1",
                              "mime_type": "image/jpeg",
                              "file_size_bytes": ${sampleJpeg.size},
                              "sha256_hex": "deadbeef",
                              "is_primary": true,
                              "url": "/api/v1/bakes/uuid-sync-photo-1/photos/photo-uuid-7",
                              "created_at": "2026-12-23T09:01:00Z"
                            }
                        """.trimIndent()
                    }
                }
                else -> 404 to """{"error":"Not found"}"""
            }
        }
        server.start()
        val baseUrl = "http://127.0.0.1:${server.port}"
        val repo = BakeSyncRepository(ioDispatcher = Dispatchers.IO, connectTimeoutMs = 2_000, readTimeoutMs = 2_000)

        try {
            val bakeWithPendingPhoto = BakeSession(
                id = "bake-1",
                bakeStage = BakeStage.COMPLETED,
                status = TimerStatus.FINISHED,
                serverUuid = "uuid-sync-photo-1",
                localPhotoPath = "/data/user/0/com.sourdough.timer/files/bake_photos/uuid-sync-photo-1.jpg",
                photoSynced = false
            )

            // 1. JSON PUT succeeds (200) but photo POST fails (500) -> MUST mark FAILED & photoSynced=false
            val partialFail = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = bakeWithPendingPhoto,
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { sampleJpeg },
                missingFileError = "Photo unreadable"
            )
            assertFalse(partialFail.photoSynced)
            assertEquals(BakeSyncStatus.FAILED, partialFail.syncStatus)
            assertEquals("Disk full during photo save", partialFail.lastSyncError)

            // 2. Unreadable local photo file -> MUST mark FAILED & photoSynced=false
            val unreadableFail = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = bakeWithPendingPhoto,
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { null },
                missingFileError = "Photo unreadable"
            )
            assertFalse(unreadableFail.photoSynced)
            assertEquals(BakeSyncStatus.FAILED, unreadableFail.syncStatus)
            assertEquals("Photo unreadable", unreadableFail.lastSyncError)

            // 3. Retry when photo POST succeeds (201) -> SYNCED & photoSynced=true
            failPhotoUpload = false
            val fullSuccess = BakeSessionTransitions.syncSingleBakeAndPhoto(
                bake = bakeWithPendingPhoto,
                baseUrl = baseUrl,
                lang = AppLanguage.EN,
                nowMs = 1_700_000_000_000L,
                syncRepository = repo,
                readPhotoBytes = { sampleJpeg },
                missingFileError = "Photo unreadable"
            )
            assertTrue(fullSuccess.photoSynced)
            assertEquals(BakeSyncStatus.SYNCED, fullSuccess.syncStatus)
            assertNull(fullSuccess.lastSyncError)
        } finally {
            server.stop()
        }
    }

    @Test
    fun statsUiStateAndFetchStatsHandleEmptyAndPopulatedResponses() = runBlocking {
        var returnEmpty = true
        val server = SimpleHttpTestServer { method, path ->
            if (method == "GET" && path == "/api/v1/stats") {
                if (returnEmpty) {
                    200 to """{"total_bakes":0,"completed_bakes":0,"active_bakes":0,"total_loaves":0,"total_flour_grams":0,"total_dough_weight_grams":0,"avg_flour_grams":0.0,"avg_hydration_pct":0.0,"avg_prep_time_minutes":0.0,"total_photos":0,"flour_mix_totals":{"white_wheat_grams":0.0,"wholemeal_grams":0.0,"rye_grams":0.0,"spelt_grams":0.0,"seed_grams":0.0},"preset_breakdown":[],"seed_breakdown":[],"recent_series":[]}"""
                } else {
                    200 to """{"total_bakes":1,"completed_bakes":1,"active_bakes":0,"total_loaves":1,"total_flour_grams":500,"total_dough_weight_grams":971,"avg_flour_grams":500.0,"avg_hydration_pct":72.0,"avg_prep_time_minutes":1365.0,"total_photos":1,"flour_mix_totals":{"white_wheat_grams":230.0,"wholemeal_grams":230.0,"rye_grams":40.0,"spelt_grams":0.0,"seed_grams":0.0},"preset_breakdown":[{"preset_id":"classic_country","bake_count":1,"total_flour_grams":500}],"seed_breakdown":[],"recent_series":[{"bake_uuid":"uuid-1","bread_cooked":"Country Sourdough • 500g","cooked_date":"2026-12-23T08:00:00Z","flour_grams":500,"weight_grams":971,"hydration_pct":72.0,"loaf_count":1,"prep_time_minutes":1365,"preset_id":"classic_country","bake_stage":"completed","has_photo":true,"primary_photo_url":"/api/v1/bakes/uuid-1/photo"}]}"""
                }
            } else {
                404 to """{"error":"Not found"}"""
            }
        }
        server.start()
        val repo = BakeSyncRepository(ioDispatcher = Dispatchers.IO, connectTimeoutMs = 2_000, readTimeoutMs = 2_000)

        try {
            val emptyRes = repo.fetchStats("http://127.0.0.1:${server.port}")
            assertTrue(emptyRes is BakeSyncResult.Success)
            val emptyUi: StatsUiState = StatsUiState.Loaded((emptyRes as BakeSyncResult.Success).data)
            assertEquals(0, (emptyUi as StatsUiState.Loaded).stats.totalBakes)

            returnEmpty = false
            val populatedRes = repo.fetchStats("http://127.0.0.1:${server.port}")
            assertTrue(populatedRes is BakeSyncResult.Success)
            val loadedUi = StatsUiState.Loaded((populatedRes as BakeSyncResult.Success).data)
            assertEquals(1, loadedUi.stats.totalBakes)
            assertEquals(1, loadedUi.stats.recentSeries.size)
            assertTrue(loadedUi.stats.recentSeries.first().hasPhoto)
        } finally {
            server.stop()
        }

        val errUi = StatsUiState.Error("Offline", isOffline = true)
        assertTrue(errUi.isOffline)
        assertEquals("Offline", errUi.message)
    }

    @Test
    fun statsScreenRendersAllExpandedV4MetricsContract() {
        val statsScreenSrc = File(locateAppMainDir(), "java/com/sourdough/timer/ui/screens/StatsScreen.kt").readText()
        val requiredRenderTokens = listOf(
            "stats.totalBatches",
            "stats.completedLoaves",
            "stats.cadence",
            "stats.weeklyLoafOutput",
            "stats.fermentationVelocityPoints",
            "stats.coldProofDistribution",
            "stats.singleVsMultiLoaf",
            "stats.hydrationSweetSpot",
            "stats.outcomeBreakdown"
        )
        for (token in requiredRenderTokens) {
            assertTrue(
                "StatsScreen.kt must render expanded metric '$token'",
                statsScreenSrc.contains(token)
            )
        }
    }

    @Test
    fun endToEndRepositoryWithEphemeralPythonServerVerifiesSplitDedupExpandedStatsOAuthLeaderboardAndFamily() = runBlocking {
        val serverRepoDir = locateSourdoughServerDir()
        Assume.assumeNotNull(
            "Skipping live Python server integration test: sibling sourdough-server repo not present",
            serverRepoDir
        )
        val resolvedServerDir = serverRepoDir!!
        val tempDir = Files.createTempDirectory("crumb-e2e-").toFile()
        val tempDb = File(tempDir, "e2e_bakes.db")
        val freePort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val baseUrl = "http://127.0.0.1:$freePort"

        val process = ProcessBuilder(
            "python3",
            "-m",
            "sourdough_server",
            "--host",
            "127.0.0.1",
            "--port",
            freePort.toString(),
            "--db",
            tempDb.absolutePath,
            "--quiet"
        ).apply {
            directory(resolvedServerDir)
            redirectErrorStream(true)
            environment()["CRUMB_ALLOW_DEV_MOCK_OAUTH"] = "true"
            environment()["CRUMB_SESSION_SECRET"] = "junit-e2e-secret"
            environment()["CRUMB_AUTH_REQUIRED"] = "false"
        }.start()

        val repo = BakeSyncRepository(
            ioDispatcher = Dispatchers.IO,
            connectTimeoutMs = 3_000,
            readTimeoutMs = 5_000,
            googleWebClientId = "test-web-client-id"
        )

        try {
            // Wait until ephemeral server passes /health
            var healthy = false
            for (attempt in 0 until 40) {
                if (!process.isAlive) {
                    val output = process.inputStream.bufferedReader().readText()
                    error("Ephemeral sourdough_server exited early (code=${process.exitValue()}): $output")
                }
                val res = repo.checkHealth(baseUrl)
                if (res is BakeSyncResult.Success && res.data.schemaVersion == 4) {
                    healthy = true
                    break
                }
                delay(125L)
            }
            assertTrue("Ephemeral sourdough_server did not become healthy at $baseUrl", healthy)

            // 1. Guest mode: core baking & multi-loaf split deduplication without signing in
            val nowMs = System.currentTimeMillis()
            val fridgeStart = nowMs - 12 * 3_600_000L
            val initialBatchUuid = UUID.randomUUID().toString()
            val initialParent = BakeSession(
                id = "parent-batch",
                slot = 0,
                name = "Three-Loaf Weekend Batch",
                flourGrams = 1500,
                loafCount = 3,
                bakeStage = BakeStage.COLD_PROOF,
                fridgeStartTimestamp = fridgeStart,
                accumulatedPrepMs = 320 * 60_000L,
                status = TimerStatus.RUNNING,
                startTimestamp = fridgeStart,
                serverUuid = initialBatchUuid,
                batchUuid = initialBatchUuid,
                bulkActualMinutes = 300,
                ambientTempC = 22.5
            )

            // Sync initial 3-loaf batch as guest
            val initialSync = repo.upsertBake(
                baseUrl,
                BakeSyncFormatter.buildBakeRecord(initialParent, AppLanguage.EN, nowMs)
            )
            assertTrue(initialSync is BakeSyncResult.Success)

            // Split loaf #1 via BakeWorkflowTransitions and sync parent + child atomically
            val stateAfterSplit1 = BakeWorkflowTransitions.splitOneLoafToBaking(
                SourdoughState(bakes = listOf(initialParent), activeBakeId = initialParent.id),
                initialParent.id,
                nowMs
            )!!
            val parentAfter1 = stateAfterSplit1.findBake(initialParent.id)!!
            val child1Done = BakeSessionTransitions.toCooling(
                stateAfterSplit1.activeBake.copy(
                    status = TimerStatus.RUNNING,
                    startTimestamp = nowMs - 50 * 60_000L
                ),
                nowMs
            ).let { BakeSessionTransitions.toFinished(it, nowMs + 60 * 60_000L) }

            val sync1 = repo.syncBakes(
                baseUrl,
                listOf(
                    BakeSyncFormatter.buildBakeRecord(parentAfter1, AppLanguage.EN, nowMs),
                    BakeSyncFormatter.buildBakeRecord(child1Done, AppLanguage.EN, nowMs)
                )
            )
            assertTrue(sync1 is BakeSyncResult.Success)

            // Split loaf #2 and finish it (16h cold proof)
            val stateAfterSplit2 = BakeWorkflowTransitions.splitOneLoafToBaking(
                stateAfterSplit1.copy(
                    bakes = stateAfterSplit1.safeBakes.map {
                        if (it.id == child1Done.id) child1Done else it
                    }
                ),
                parentAfter1.id,
                nowMs + 4 * 3_600_000L
            )!!
            val parentAfter2 = stateAfterSplit2.findBake(initialParent.id)!!
            val child2Done = BakeSessionTransitions.toCooling(
                stateAfterSplit2.activeBake.copy(
                    status = TimerStatus.RUNNING,
                    startTimestamp = nowMs + 4 * 3_600_000L - 48 * 60_000L
                ),
                nowMs + 4 * 3_600_000L
            ).let { BakeSessionTransitions.toFinished(it, nowMs + 5 * 3_600_000L) }

            val sync2 = repo.syncBakes(
                baseUrl,
                listOf(
                    BakeSyncFormatter.buildBakeRecord(parentAfter2, AppLanguage.EN, nowMs + 4 * 3_600_000L),
                    BakeSyncFormatter.buildBakeRecord(child2Done, AppLanguage.EN, nowMs + 4 * 3_600_000L)
                )
            )
            assertTrue(sync2 is BakeSyncResult.Success)

            // Bake & finish the final loaf (#3) remaining on the parent (20h cold proof)
            val parentDone = BakeSessionTransitions.toBaking(
                parentAfter2,
                nowMs + 8 * 3_600_000L
            ).let {
                BakeSessionTransitions.toCooling(
                    it.copy(status = TimerStatus.RUNNING, startTimestamp = nowMs + 8 * 3_600_000L - 52 * 60_000L),
                    nowMs + 8 * 3_600_000L
                )
            }.let { BakeSessionTransitions.toFinished(it, nowMs + 9 * 3_600_000L) }

            val sync3 = repo.upsertBake(
                baseUrl,
                BakeSyncFormatter.buildBakeRecord(parentDone, AppLanguage.EN, nowMs + 9 * 3_600_000L)
            )
            assertTrue(sync3 is BakeSyncResult.Success)

            // Verify /api/v1/stats deduplicates multi-loaf split accurately (3 loaves, 1500g flour, 1 batch)
            val guestStatsRes = repo.fetchStats(baseUrl)
            assertTrue(guestStatsRes is BakeSyncResult.Success)
            val guestStats = (guestStatsRes as BakeSyncResult.Success).data
            assertEquals(1, guestStats.totalBatches)
            assertEquals(3, guestStats.totalLoaves)
            assertEquals(3, guestStats.completedLoaves)
            assertEquals(1500, guestStats.totalFlourGrams)
            assertEquals(1, guestStats.singleVsMultiLoaf.multiLoafBatches)
            assertEquals(0, guestStats.singleVsMultiLoaf.singleLoafBatches)
            assertEquals(1, guestStats.cadence.bakesLast7Days)
            assertEquals(3, guestStats.cadence.loavesLast30Days)
            assertTrue(guestStats.cadence.currentWeeklyStreak >= 1)
            assertEquals(3, guestStats.weeklyLoafOutput.sumOf { it.loaves })
            assertEquals(1500, guestStats.weeklyLoafOutput.sumOf { it.flourGrams })
            assertEquals(1, guestStats.fermentationVelocityPoints.size)
            assertEquals(
                3,
                guestStats.coldProofDistribution.under8h +
                    guestStats.coldProofDistribution.optimal8To16h +
                    guestStats.coldProofDistribution.optimal16To24h +
                    guestStats.coldProofDistribution.over24h
            )
            assertEquals(72.0, guestStats.hydrationSweetSpot.avgPct, 1e-6)
            assertTrue(guestStats.outcomeBreakdown.isNotEmpty())

            // 2. Mocked Google OAuth (no passwords) + Leaderboards + Other users' stats
            val aliceAuth = repo.signInWithGoogle(baseUrl, "mock:alice-sub|Alice|alice@crumb.test")
            assertTrue(aliceAuth is BakeSyncResult.Success)
            val alice = (aliceAuth as BakeSyncResult.Success).data

            val bobAuth = repo.signInWithGoogle(baseUrl, "mock:bob-sub|Bob|bob@crumb.test")
            assertTrue(bobAuth is BakeSyncResult.Success)
            val bob = (bobAuth as BakeSyncResult.Success).data

            val aliceBake = BakeSession(
                id = "alice-1",
                name = "Alice Tartine",
                flourGrams = 1000,
                loafCount = 2,
                bakeStage = BakeStage.COMPLETED,
                status = TimerStatus.FINISHED,
                serverUuid = UUID.randomUUID().toString(),
                flourMix = FlourMixPreset.TARTINE_COUNTRY.toConfig(),
                bulkActualMinutes = 270,
                coldProofActualMinutes = 840,
                bakeActualMinutes = 50,
                ambientTempC = 23.0
            )
            val aliceSync = repo.upsertBake(
                baseUrl,
                BakeSyncFormatter.buildBakeRecord(aliceBake, AppLanguage.EN, nowMs),
                authToken = alice.token
            )
            assertTrue(aliceSync is BakeSyncResult.Success)

            val lbRes = repo.fetchLeaderboard(baseUrl, period = "all", authToken = bob.token)
            assertTrue(lbRes is BakeSyncResult.Success)
            val aliceEntry = (lbRes as BakeSyncResult.Success).data.entries.firstOrNull {
                it.userUuid == alice.user.userUuid
            }
            assertNotNull(aliceEntry)
            assertEquals(2, aliceEntry!!.totalLoaves)
            assertEquals(1, aliceEntry.totalBatches)
            assertEquals(1000, aliceEntry.totalFlourGrams)

            val aliceStatsByBob = repo.fetchUserStats(baseUrl, alice.user.userUuid, authToken = bob.token)
            assertTrue(aliceStatsByBob is BakeSyncResult.Success)
            assertEquals(2, (aliceStatsByBob as BakeSyncResult.Success).data.stats.totalLoaves)
            assertEquals(1, aliceStatsByBob.data.stats.totalBatches)

            // Opting out blocks non-family users from reading stats (403)
            val optOutRes = repo.updateMe(baseUrl, alice.token, leaderboardOptIn = false)
            assertTrue("updateMe(leaderboardOptIn=false) failed: $optOutRes", optOutRes is BakeSyncResult.Success)
            val blockedStats = repo.fetchUserStats(baseUrl, alice.user.userUuid, authToken = bob.token)
            assertTrue("Expected 403 Failure for opted-out user stats, got: $blockedStats", blockedStats is BakeSyncResult.Failure)
            assertEquals(403, (blockedStats as BakeSyncResult.Failure).httpStatus)

            // 3. Family creation, join, active bake visibility, stretch-and-fold continuation & oven timers
            val famCreate = repo.createFamily(baseUrl, alice.token, "Sourdough Kitchen")
            assertTrue(famCreate is BakeSyncResult.Success)
            val family = (famCreate as BakeSyncResult.Success).data

            val famJoin = repo.joinFamily(baseUrl, bob.token, family.inviteCode)
            assertTrue(famJoin is BakeSyncResult.Success)

            val sharedBulkUuid = UUID.randomUUID().toString()
            val sharedBulk = BakeSession(
                id = "fam-bulk",
                name = "Family Country Loaf",
                flourGrams = 600,
                loafCount = 1,
                bakeStage = BakeStage.BULK_FERMENTATION,
                status = TimerStatus.RUNNING,
                startTimestamp = nowMs - 40 * 60_000L,
                serverUuid = sharedBulkUuid,
                batchUuid = sharedBulkUuid,
                shareWithFamily = true
            )
            val sharedUpsert = repo.upsertBake(
                baseUrl,
                BakeSyncFormatter.buildBakeRecord(sharedBulk, AppLanguage.EN, nowMs),
                authToken = alice.token
            )
            assertTrue(sharedUpsert is BakeSyncResult.Success)
            val initialVer = (sharedUpsert as BakeSyncResult.Success).data.version

            val bobSeesBakes = repo.fetchFamilyBakes(baseUrl, bob.token)
            assertTrue(bobSeesBakes is BakeSyncResult.Success)
            val visibleBake = (bobSeesBakes as BakeSyncResult.Success).data.bakes.firstOrNull {
                it.bakeUuid == sharedBulkUuid
            }
            assertNotNull(visibleBake)
            assertEquals("bulk_fermentation", visibleBake!!.bakeStage)

            // Bob checks off fold 1 & 2 on Alice's shared bake
            val fold1Res = repo.performFamilyBakeAction(
                baseUrl,
                bob.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "toggle_fold",
                    expectedVersion = initialVer,
                    stepId = 1,
                    checked = true
                )
            )
            assertTrue(fold1Res is BakeSyncResult.Success)
            val afterFold1 = (fold1Res as BakeSyncResult.Success).data.bake
            assertTrue(1 in afterFold1.checkedSteps)
            assertEquals(1, afterFold1.completedFoldCount)
            assertEquals("Bob", afterFold1.lastUpdatedByName)
            assertEquals(initialVer + 1, afterFold1.version)

            // Advance through shaping/cold_proof into baking, start oven timer, adjust oven phase, pause
            val toShape = repo.performFamilyBakeAction(
                baseUrl,
                bob.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "advance_stage",
                    expectedVersion = afterFold1.version,
                    targetStage = "baking"
                )
            )
            assertTrue(toShape is BakeSyncResult.Success)
            val bakingRec = (toShape as BakeSyncResult.Success).data.bake
            assertEquals("baking", bakingRec.bakeStage)
            assertEquals("idle", bakingRec.timerStatus)

            val ovenStart = repo.performFamilyBakeAction(
                baseUrl,
                bob.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "timer_control",
                    expectedVersion = bakingRec.version,
                    command = "start"
                )
            )
            assertTrue(ovenStart is BakeSyncResult.Success)
            val runningOven = (ovenStart as BakeSyncResult.Success).data.bake
            assertEquals("running", runningOven.timerStatus)
            assertNotNull(runningOven.stageStartMs)

            val ovenAdjust1 = repo.performFamilyBakeAction(
                baseUrl,
                alice.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "adjust_oven_phase",
                    expectedVersion = runningOven.version,
                    phase = "closed",
                    deltaMinutes = 1
                )
            )
            assertTrue("adjust_oven_phase #1 failed: $ovenAdjust1", ovenAdjust1 is BakeSyncResult.Success)
            val adjustedOven1 = (ovenAdjust1 as BakeSyncResult.Success).data.bake
            assertEquals(1, adjustedOven1.ovenClosedDeltaMin)
            assertEquals(runningOven.version + 1, adjustedOven1.version)
            assertEquals("Alice", adjustedOven1.lastUpdatedByName)

            val ovenAdjust2 = repo.performFamilyBakeAction(
                baseUrl,
                alice.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "adjust_oven_phase",
                    expectedVersion = adjustedOven1.version,
                    phase = "closed",
                    deltaMinutes = 1
                )
            )
            assertTrue("adjust_oven_phase #2 failed: $ovenAdjust2", ovenAdjust2 is BakeSyncResult.Success)
            val adjustedOven = (ovenAdjust2 as BakeSyncResult.Success).data.bake
            assertEquals(2, adjustedOven.ovenClosedDeltaMin)
            assertEquals(adjustedOven1.version + 1, adjustedOven.version)
            assertEquals("Alice", adjustedOven.lastUpdatedByName)

            val ovenPause = repo.performFamilyBakeAction(
                baseUrl,
                bob.token,
                sharedBulkUuid,
                FamilyBakeActionRequest(
                    action = "timer_control",
                    expectedVersion = adjustedOven.version,
                    command = "pause"
                )
            )
            assertTrue(ovenPause is BakeSyncResult.Success)
            assertEquals("paused", (ovenPause as BakeSyncResult.Success).data.bake.timerStatus)
        } finally {
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun localTestSignInWorksAgainstEphemeralPythonServerWithoutGoogleOAuth() = runBlocking {
        val serverRepoDir = locateSourdoughServerDir()
        Assume.assumeNotNull(
            "Skipping live Python server integration test: sibling sourdough-server repo not present",
            serverRepoDir
        )
        val resolvedServerDir = serverRepoDir!!
        val tempDir = Files.createTempDirectory("crumb-local-auth-e2e-").toFile()
        val tempDb = File(tempDir, "e2e_local_auth.db")
        val freePort = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val baseUrl = "http://127.0.0.1:$freePort"

        val process = ProcessBuilder(
            "python3",
            "-m",
            "sourdough_server",
            "--host",
            "127.0.0.1",
            "--port",
            freePort.toString(),
            "--db",
            tempDb.absolutePath,
            "--quiet"
        ).apply {
            directory(resolvedServerDir)
            redirectErrorStream(true)
            environment()["CRUMB_ALLOW_DEV_MOCK_OAUTH"] = "false"
            environment()["CRUMB_AUTH_REQUIRED"] = "false"
            environment()["GOOGLE_CLIENT_ID"] = ""
            environment()["GOOGLE_CLIENT_IDS"] = ""
            environment()["CRUMB_SESSION_SECRET"] = "junit-local-auth-secret"
        }.start()

        val repo = BakeSyncRepository(
            ioDispatcher = Dispatchers.IO,
            connectTimeoutMs = 3_000,
            readTimeoutMs = 5_000
        )

        try {
            var healthy = false
            for (attempt in 0 until 40) {
                if (!process.isAlive) {
                    val output = process.inputStream.bufferedReader().readText()
                    error("Ephemeral sourdough_server exited early (code=${process.exitValue()}): $output")
                }
                val res = repo.checkHealth(baseUrl)
                if (res is BakeSyncResult.Success && res.data.schemaVersion == 4) {
                    assertFalse(res.data.authConfigured)
                    healthy = true
                    break
                }
                delay(125L)
            }
            assertTrue("Ephemeral sourdough_server did not become healthy at $baseUrl", healthy)

            // /api/v1/auth/google still rejects mock tokens with 503 when Google OAuth is unconfigured
            val googleErr = repo.signInWithGoogle(baseUrl, "mock:bad|Bad|bad@local.crumb")
            assertTrue(googleErr is BakeSyncResult.Failure)
            assertEquals(503, (googleErr as BakeSyncResult.Failure).httpStatus)

            // /api/v1/auth/local succeeds with 200 without Google OAuth configured
            val localRes = repo.signInLocal(baseUrl, "Argan Baker", "argan@local.crumb")
            assertTrue("Expected signInLocal success, got $localRes", localRes is BakeSyncResult.Success)
            val session = (localRes as BakeSyncResult.Success).data
            assertTrue(session.token.isNotBlank())
            assertEquals("Argan Baker", session.user.displayName)
            assertEquals("argan@local.crumb", session.user.email)

            val meRes = repo.fetchMe(baseUrl, session.token)
            assertTrue(meRes is BakeSyncResult.Success)
            assertEquals(session.user.userUuid, (meRes as BakeSyncResult.Success).data.userUuid)

            // Blank email in signInDevMock omits email (passes null) so distinct non-ASCII / punctuation names never collide on baker@local.crumb
            val vmSrc = File(locateAppMainDir(), "java/com/sourdough/timer/ui/SourdoughViewModel.kt").readText()
            val signInDevMockBody = vmSrc.substringAfter("fun signInDevMock(").substringBefore("private suspend fun handleAuthResult(")
            assertTrue(signInDevMockBody.contains("email.trim().ifEmpty { null }"))
            assertFalse(signInDevMockBody.contains("@local.crumb"))

            val nonAsciiInputs = listOf("面包", "빵", "!!!", "Baker")
            val nonAsciiUsers = nonAsciiInputs.map { rawName ->
                val res = repo.signInLocal(baseUrl, rawName, null)
                assertTrue("Expected signInLocal success for '$rawName', got $res", res is BakeSyncResult.Success)
                (res as BakeSyncResult.Success).data.user
            }
            assertEquals(
                "Expected distinct user_uuids for non-ASCII / punctuation names, got ${nonAsciiUsers.map { it.userUuid to it.email }}",
                nonAsciiInputs.size,
                nonAsciiUsers.map { it.userUuid }.toSet().size
            )
            assertEquals(
                nonAsciiInputs.size,
                nonAsciiUsers.map { it.email }.toSet().size
            )
        } finally {
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            tempDir.deleteRecursively()
        }
    }

    private fun locateSourdoughServerDir(): File? {
        val candidates = listOf(
            File("../sourdough-server"),
            File("/home/argan/sourdough-server")
        )
        return candidates.firstOrNull {
            it.isDirectory && File(it, "sourdough_server/__main__.py").isFile
        }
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

    private class SimpleHttpTestServer(
        private val handler: (method: String, path: String) -> Pair<Int, String>
    ) {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val running = AtomicBoolean(false)
        private val executor = Executors.newCachedThreadPool()

        val port: Int get() = socket.localPort

        fun start() {
            running.set(true)
            executor.submit {
                while (running.get()) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.submit { handleClient(client) }
                }
            }
        }

        fun stop() {
            running.set(false)
            try {
                socket.close()
            } catch (_: Exception) {
            }
            executor.shutdownNow()
        }

        private fun handleClient(client: java.net.Socket) {
            client.use { conn ->
                val input = BufferedInputStream(conn.getInputStream())
                val requestLine = readLineCrLf(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1].substringBefore("?")

                var contentLength = 0
                while (true) {
                    val headerLine = readLineCrLf(input) ?: break
                    if (headerLine.isEmpty()) break
                    val colonIdx = headerLine.indexOf(':')
                    if (colonIdx > 0 && headerLine.substring(0, colonIdx).trim().equals("Content-Length", ignoreCase = true)) {
                        contentLength = headerLine.substring(colonIdx + 1).trim().toIntOrNull() ?: 0
                    }
                }
                if (contentLength > 0) {
                    val drain = ByteArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = input.read(drain, read, contentLength - read)
                        if (n <= 0) break
                        read += n
                    }
                }

                val (status, jsonBody) = handler(method, path)
                val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
                val reason = when (status) {
                    200 -> "OK"
                    201 -> "Created"
                    500 -> "Internal Server Error"
                    else -> "Error"
                }
                val header = "HTTP/1.1 $status $reason\r\n" +
                    "Content-Type: application/json; charset=utf-8\r\n" +
                    "Content-Length: ${bodyBytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                val out = conn.getOutputStream()
                out.write(header.toByteArray(Charsets.US_ASCII))
                out.write(bodyBytes)
                out.flush()
            }
        }

        private fun readLineCrLf(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            while (true) {
                val b = input.read()
                if (b == -1) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) {
                    if (sb.isNotEmpty() && sb[sb.length - 1] == '\r') {
                        sb.deleteCharAt(sb.length - 1)
                    }
                    return sb.toString()
                }
                sb.append(b.toChar())
            }
        }
    }
}
