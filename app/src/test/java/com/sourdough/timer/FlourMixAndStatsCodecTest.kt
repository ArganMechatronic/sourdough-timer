package com.sourdough.timer

import com.sourdough.timer.data.AmbientTemperatureRepository
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeExtrasCodec
import com.sourdough.timer.data.BakeJsonCodec
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeSessionCodec
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.IngredientSkus
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SeedAddition
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TimerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlourMixAndStatsCodecTest {

    @Test
    fun allFivePresetsCalculateExactIngredientsAndHydrationRanges() {
        // 1. Classic Country default at 500g matches legacy exact numbers
        val classic = FlourMixPreset.CLASSIC_COUNTRY.toConfig()
        val classicIng = ScalingCalculator.ingredients(500, 1, classic)
        assertEquals(230, classicIng.whiteWheatGrams)
        assertEquals(230, classicIng.wholemealGrams)
        assertEquals(40, classicIng.ryeGrams)
        assertEquals(350, classicIng.waterMinGrams)
        assertEquals(360, classicIng.waterNominalGrams)
        assertEquals(370, classicIng.waterMaxGrams)
        assertEquals(11, classicIng.saltGrams)
        assertEquals(100, classicIng.activeStarterGrams)
        assertEquals(0, classicIng.totalSeedGrams)
        assertEquals(971, classicIng.totalDoughWeightGrams)

        // 2. Tartine 90/10 at 1000g
        val tartine = ScalingCalculator.ingredients(1000, 2, FlourMixPreset.TARTINE_COUNTRY.toConfig())
        assertEquals(900, tartine.whiteWheatGrams)
        assertEquals(100, tartine.wholemealGrams)
        assertEquals(0, tartine.ryeGrams)
        assertEquals(75.0, tartine.hydrationPct, 1e-6)
        assertEquals(730, tartine.waterMinGrams)
        assertEquals(750, tartine.waterNominalGrams)
        assertEquals(770, tartine.waterMaxGrams)

        // 3. Wholemeal Hearth at 500g
        val wholemeal = ScalingCalculator.ingredients(500, 1, FlourMixPreset.WHOLEMEAL_HEARTH.toConfig())
        assertEquals(200, wholemeal.whiteWheatGrams)
        assertEquals(300, wholemeal.wholemealGrams)
        assertEquals(0, wholemeal.ryeGrams)
        assertEquals(390, wholemeal.waterNominalGrams)

        // 4. Rye & Wheat at 500g
        val ryeWheat = ScalingCalculator.ingredients(500, 1, FlourMixPreset.RYE_WHEAT.toConfig())
        assertEquals(325, ryeWheat.whiteWheatGrams)
        assertEquals(75, ryeWheat.wholemealGrams)
        assertEquals(100, ryeWheat.ryeGrams)
        assertEquals(380, ryeWheat.waterNominalGrams)

        // 5. Seeded Multigrain at 1000g
        val seededConfig = FlourMixPreset.SEEDED_MULTIGRAIN.toConfig()
        val seeded = ScalingCalculator.ingredients(1000, 2, seededConfig)
        assertEquals(700, seeded.whiteWheatGrams)
        assertEquals(200, seeded.wholemealGrams)
        assertEquals(100, seeded.ryeGrams)
        assertEquals(200, seeded.totalSeedGrams)
        assertEquals(5, seeded.seedItems.size)
        assertEquals(80.0, seeded.hydrationPct, 1e-6)
        assertEquals(800, seeded.waterNominalGrams)
        assertEquals(22, seeded.saltGrams)
        assertEquals(200, seeded.activeStarterGrams)
        assertEquals(1000 + 800 + 22 + 200 + 200, seeded.totalDoughWeightGrams)

        val displayEn = ScalingCalculator.scaledIngredientsList(1000, 2, AppLanguage.EN, seededConfig)
        val displayFr = ScalingCalculator.scaledIngredientsList(1000, 2, AppLanguage.FR, seededConfig)
        assertTrue(displayEn.any { it.id == "seeds" && it.title.contains("200g seeds") })
        assertTrue(displayFr.any { it.id == "seeds" && it.title.contains("200g de graines") })

        val noSeedsDisplay = ScalingCalculator.scaledIngredientsList(500, 1, AppLanguage.EN, classic)
        assertFalse(noSeedsDisplay.any { it.id == "seeds" })
    }

    @Test
    fun deterministicThreeWayFlourRebalancingPreservesSumAt100() {
        val start = FlourMixPreset.CLASSIC_COUNTRY.toConfig() // 46 / 46 / 8

        // Adjusting Rye +5 absorbs from White Wheat
        val plusRye = start.adjustFlourPct(FlourAdjustTarget.RYE, 5)
        assertEquals(FlourMixConfig.CUSTOM_PRESET_ID, plusRye.presetId)
        assertEquals(41, plusRye.whiteWheatPct)
        assertEquals(46, plusRye.wholemealPct)
        assertEquals(13, plusRye.ryePct)

        // Adjusting Rye -5 twice from 46/46/8 -> 51/46/3 -> 54/46/0 (clamps cleanly at 0)
        val minusRye1 = start.adjustFlourPct(FlourAdjustTarget.RYE, -5)
        assertEquals(51, minusRye1.whiteWheatPct)
        assertEquals(46, minusRye1.wholemealPct)
        assertEquals(3, minusRye1.ryePct)

        val minusRye2 = minusRye1.adjustFlourPct(FlourAdjustTarget.RYE, -5)
        assertEquals(54, minusRye2.whiteWheatPct)
        assertEquals(46, minusRye2.wholemealPct)
        assertEquals(0, minusRye2.ryePct)

        // Adjusting Wholemeal +5 absorbs from White Wheat
        val plusWhole = start.adjustFlourPct(FlourAdjustTarget.WHOLEMEAL, 5)
        assertEquals(41, plusWhole.whiteWheatPct)
        assertEquals(51, plusWhole.wholemealPct)
        assertEquals(8, plusWhole.ryePct)

        // Adjusting White Wheat +5 absorbs from Wholemeal
        val plusWhite = start.adjustFlourPct(FlourAdjustTarget.WHITE_WHEAT, 5)
        assertEquals(51, plusWhite.whiteWheatPct)
        assertEquals(41, plusWhite.wholemealPct)
        assertEquals(8, plusWhite.ryePct)

        // Boundary carry-over across 2nd absorber when 1st absorber hits 0
        val edgeRye = FlourMixConfig(whiteWheatPct = 2, wholemealPct = 98, ryePct = 0)
            .adjustFlourPct(FlourAdjustTarget.RYE, 5)
        assertEquals(0, edgeRye.whiteWheatPct)
        assertEquals(95, edgeRye.wholemealPct)
        assertEquals(5, edgeRye.ryePct)

        val edgeWhite = FlourMixConfig(whiteWheatPct = 0, wholemealPct = 5, ryePct = 95)
            .adjustFlourPct(FlourAdjustTarget.WHITE_WHEAT, 10)
        assertEquals(10, edgeWhite.whiteWheatPct)
        assertEquals(0, edgeWhite.wholemealPct)
        assertEquals(90, edgeWhite.ryePct)
    }

    @Test
    fun seedHydrationInteractionCapAndCustomizationLockWorkCorrectly() {
        val classic = FlourMixPreset.CLASSIC_COUNTRY.toConfig()
        assertEquals(72.0, classic.hydrationPct, 1e-6)
        assertFalse(classic.hydrationCustomized)

        // Adding 10% sesame -> hydration auto-adjusts by +2.5% to 74.5%
        val withSesame = classic.setSeedPct(IngredientSkus.SEED_SESAME, 10)
        assertEquals(10, withSesame.totalSeedPct)
        assertEquals(74.5, withSesame.hydrationPct, 1e-6)
        assertFalse(withSesame.hydrationCustomized)

        // Adding 15% sunflower + 10% pumpkin -> capped at 30% total (10 + 15 + 5)
        val withSunflower = withSesame.setSeedPct(IngredientSkus.SEED_SUNFLOWER, 15)
        val withPumpkin = withSunflower.setSeedPct(IngredientSkus.SEED_PUMPKIN, 10)
        assertEquals(30, withPumpkin.totalSeedPct)
        assertEquals(5, withPumpkin.seedPct(IngredientSkus.SEED_PUMPKIN))
        assertEquals(79.5, withPumpkin.hydrationPct, 1e-6)

        // Manual hydration adjustment locks hydration against subsequent seed changes
        val customHydration = withPumpkin.adjustHydration(1.0)
        assertTrue(customHydration.hydrationCustomized)
        assertEquals(80.5, customHydration.hydrationPct, 1e-6)

        val afterSeedRemoval = customHydration.setSeedPct(IngredientSkus.SEED_SESAME, 0)
        assertEquals(20, afterSeedRemoval.totalSeedPct)
        assertTrue(afterSeedRemoval.hydrationCustomized)
        assertEquals(80.5, afterSeedRemoval.hydrationPct, 1e-6)

        // Selecting Seeded Multigrain resets hydrationCustomized and keeps 80.0% default
        val presetReset = FlourMixPreset.SEEDED_MULTIGRAIN.toConfig()
        assertFalse(presetReset.hydrationCustomized)
        assertEquals(80.0, presetReset.hydrationPct, 1e-6)
        val reducedSeedPreset = presetReset.adjustSeedPct(IngredientSkus.SEED_SESAME, -5)
        assertEquals(15, reducedSeedPreset.totalSeedPct)
        assertEquals(79.0, reducedSeedPreset.hydrationPct, 1e-6)
    }

    @Test
    fun bakeSessionCodecPreserves20FieldsAndExtrasCodecHydratesDataStore() {
        val mix = FlourMixPreset.SEEDED_MULTIGRAIN.toConfig()
            .adjustFlourPct(FlourAdjustTarget.RYE, 5)
            .adjustHydration(1.5)
        val bake = BakeSession(
            id = "bake-v3",
            slot = 1,
            name = "Seeded Country",
            flourGrams = 800,
            loafCount = 2,
            bakeStage = BakeStage.COMPLETED,
            status = TimerStatus.FINISHED,
            accumulatedPrepMs = 55_000_000L,
            serverUuid = "uuid-v3-keep",
            syncStatus = BakeSyncStatus.SYNCED,
            flourMix = mix,
            localPhotoPath = "/data/user/0/com.sourdough.timer/files/bake_photos/uuid-v3-keep.jpg",
            photoSynced = true,
            completedFoldCount = 5,
            autolyseActualMinutes = 22,
            bulkActualMinutes = 305,
            coldProofActualMinutes = 840,
            bakeActualMinutes = 52,
            coolingActualMinutes = 60
        )

        val encodedCore = BakeSessionCodec.encode(listOf(bake))
        assertEquals(20, encodedCore.split("\t").size)

        val encodedExtras = BakeExtrasCodec.encode(listOf(bake))
        val hydratedState = SourdoughDataStore.mapValuesToState(
            langCode = "fr",
            bakesEncoded = encodedCore,
            bakeExtrasEncoded = encodedExtras,
            activeBakeId = "bake-v3"
        )

        val restored = hydratedState.activeBake
        assertEquals("bake-v3", restored.id)
        assertEquals(mix, restored.flourMix)
        assertEquals("/data/user/0/com.sourdough.timer/files/bake_photos/uuid-v3-keep.jpg", restored.localPhotoPath)
        assertTrue(restored.photoSynced)
        assertEquals(5, restored.completedFoldCount)
        assertEquals(22, restored.autolyseActualMinutes)
        assertEquals(305, restored.bulkActualMinutes)
        assertEquals(840, restored.coldProofActualMinutes)
        assertEquals(52, restored.bakeActualMinutes)
        assertEquals(60, restored.coolingActualMinutes)

        // Reset preserves flourMix while clearing photo, telemetry, syncStatus, and rotating serverUuid
        val afterReset = restored.afterReset()
        assertEquals(mix, afterReset.flourMix)
        assertEquals(800, afterReset.flourGrams)
        assertEquals(2, afterReset.loafCount)
        assertNull(afterReset.localPhotoPath)
        assertFalse(afterReset.photoSynced)
        assertEquals(0, afterReset.completedFoldCount)
        assertEquals(0, afterReset.autolyseActualMinutes)
        assertEquals(0, afterReset.bulkActualMinutes)
        assertEquals(0, afterReset.coldProofActualMinutes)
        assertEquals(0, afterReset.bakeActualMinutes)
        assertEquals(0, afterReset.coolingActualMinutes)
        assertEquals(BakeSyncStatus.IDLE, afterReset.syncStatus)
        assertNull(afterReset.lastSyncError)
        assertNotEquals("uuid-v3-keep", afterReset.serverUuid)
    }

    @Test
    fun pureKotlinJsonCodecRoundTripsRichPayloadIngredientsPhotoAndStats() {
        val t0 = 1_700_000_000_000L
        val midBulkBake = BakeSession(
            id = "bake-mid-bulk",
            flourGrams = 1000,
            loafCount = 2,
            bakeStage = BakeStage.BULK_FERMENTATION,
            status = TimerStatus.RUNNING,
            startTimestamp = t0 - 150 * 60_000L,
            checkedIds = setOf(1, 2, 3),
            serverUuid = "uuid-rich-1",
            flourMix = FlourMixPreset.SEEDED_MULTIGRAIN.toConfig(),
            autolyseActualMinutes = 25
        )

        val payload = BakeSyncFormatter.buildBakeRecord(midBulkBake, AppLanguage.EN, t0)
        assertEquals("seeded_multigrain", payload.presetId)
        assertEquals(80.0, payload.hydrationPct, 1e-6)
        assertEquals(800, payload.waterGrams)
        assertEquals(22, payload.saltGrams)
        assertEquals(200, payload.starterGrams)
        assertEquals(200, payload.totalSeedGrams)
        assertEquals(3, payload.completedFoldCount)
        assertEquals(25, payload.autolyseMinutes)
        assertEquals(150, payload.bulkMinutes)
        assertEquals(11, payload.ingredients.size) // 3 flours + 5 seeds + water + salt + starter

        val json = BakeJsonCodec.encodeBakeRecord(payload)
        assertTrue(json.contains("\"preset_id\":\"seeded_multigrain\""))
        assertTrue(json.contains("\"hydration_pct\":80.0"))
        assertTrue(json.contains("\"completed_fold_count\":3"))
        assertTrue(json.contains("\"ingredients\":["))
        assertTrue(json.contains("\"sku\":\"SEED-SESAME\""))

        val serverBakeJson = """
            {
              "id": 9,
              "bake_uuid": "uuid-rich-1",
              "bread_cooked": "Country Sourdough • 1000g",
              "date": "2026-12-23T08:00:00Z",
              "weight_grams": 2222,
              "prep_time_minutes": 150,
              "loaf_count": 2,
              "flour_grams": 1000,
              "slot": 0,
              "bake_stage": "bulk_fermentation",
              "oven_phase": "closed",
              "timer_status": "running",
              "accumulated_prep_ms": 1500000,
              "fridge_start_ms": null,
              "stage_start_ms": 1699991000000,
              "paused_elapsed_ms": 0,
              "checked_steps": [1, 2, 3],
              "checked_ingredients": ["flour", "seeds"],
              "notes": "",
              "preset_id": "seeded_multigrain",
              "hydration_pct": 80.0,
              "water_grams": 800,
              "salt_grams": 22,
              "starter_grams": 200,
              "total_seed_grams": 200,
              "fold_count": 6,
              "completed_fold_count": 3,
              "autolyse_minutes": 25,
              "bulk_minutes": 150,
              "cold_proof_minutes": 0,
              "bake_minutes": 0,
              "cooling_minutes": 0,
              "ambient_temp_c": 22.5,
              "outcome": "great",
              "photo_count": 1,
              "primary_photo_url": "/api/v1/bakes/uuid-rich-1/photo",
              "ingredients": [
                {"sku":"FLOUR-WHEAT-WHITE","category":"flour","name":"White Wheat Flour","grams":700.0,"bakers_pct":70.0,"flour_share_pct":70.0},
                {"sku":"SEED-SESAME","category":"seed","name":"Sesame","grams":50.0,"bakers_pct":5.0,"flour_share_pct":null}
              ],
              "created_at": "2026-12-23T08:00:00Z",
              "updated_at": "2026-12-23T08:01:00Z"
            }
        """.trimIndent()
        val parsedRecord = BakeJsonCodec.parsePersistedBake(serverBakeJson)
        assertEquals("seeded_multigrain", parsedRecord.presetId)
        assertEquals(80.0, parsedRecord.hydrationPct, 1e-6)
        assertEquals(200, parsedRecord.totalSeedGrams)
        assertEquals(22.5, parsedRecord.ambientTempC!!, 1e-6)
        assertEquals("great", parsedRecord.outcome)
        assertEquals(1, parsedRecord.photoCount)
        assertEquals("/api/v1/bakes/uuid-rich-1/photo", parsedRecord.primaryPhotoUrl)
        assertEquals(2, parsedRecord.ingredients.size)
        assertNull(parsedRecord.ingredients[1].flourSharePct)

        val photoJson = """
            {
              "id": 4,
              "photo_uuid": "photo-uuid-4",
              "bake_uuid": "uuid-rich-1",
              "mime_type": "image/jpeg",
              "file_size_bytes": 123456,
              "sha256_hex": "deadbeef",
              "width_px": 1505,
              "height_px": 2000,
              "caption": "Crumb shot",
              "is_primary": true,
              "url": "/api/v1/bakes/uuid-rich-1/photos/photo-uuid-4",
              "created_at": "2026-12-23T09:00:00Z"
            }
        """.trimIndent()
        val parsedPhoto = BakeJsonCodec.parseUploadedPhoto(photoJson)
        assertEquals(4, parsedPhoto.id)
        assertEquals("photo-uuid-4", parsedPhoto.photoUuid)
        assertEquals(1505, parsedPhoto.widthPx)
        assertEquals(2000, parsedPhoto.heightPx)
        assertTrue(parsedPhoto.isPrimary)

        val statsJson = """
            {
              "total_bakes": 3,
              "completed_bakes": 2,
              "active_bakes": 1,
              "total_loaves": 4,
              "total_flour_grams": 2000,
              "total_dough_weight_grams": 4164,
              "avg_flour_grams": 666.7,
              "avg_hydration_pct": 75.5,
              "avg_prep_time_minutes": 920.0,
              "total_photos": 2,
              "flour_mix_totals": {
                "white_wheat_grams": 1160.0,
                "wholemeal_grams": 660.0,
                "rye_grams": 180.0,
                "spelt_grams": 0.0,
                "seed_grams": 200.0
              },
              "preset_breakdown": [
                {"preset_id": "classic_country", "bake_count": 2, "total_flour_grams": 1000},
                {"preset_id": "seeded_multigrain", "bake_count": 1, "total_flour_grams": 1000}
              ],
              "seed_breakdown": [
                {"sku": "SEED-SESAME", "name_en": "Sesame", "name_fr": "Sésame", "total_grams": 50.0, "bake_count": 1}
              ],
              "recent_series": [
                {
                  "bake_uuid": "uuid-rich-1",
                  "bread_cooked": "Seeded Loaf",
                  "cooked_date": "2026-12-23T08:00:00Z",
                  "flour_grams": 1000,
                  "weight_grams": 2222,
                  "hydration_pct": 80.0,
                  "loaf_count": 2,
                  "prep_time_minutes": 150,
                  "preset_id": "seeded_multigrain",
                  "bake_stage": "bulk_fermentation",
                  "has_photo": true,
                  "primary_photo_url": "/api/v1/bakes/uuid-rich-1/photo"
                }
              ]
            }
        """.trimIndent()
        val stats = BakeJsonCodec.parseStatsResponse(statsJson)
        assertEquals(3, stats.totalBakes)
        assertEquals(2, stats.completedBakes)
        assertEquals(1, stats.activeBakes)
        assertEquals(4, stats.totalLoaves)
        assertEquals(2000, stats.totalFlourGrams)
        assertEquals(75.5, stats.avgHydrationPct, 1e-6)
        assertEquals(1160.0, stats.flourMixTotals.whiteWheatGrams, 1e-6)
        assertEquals(200.0, stats.flourMixTotals.seedGrams, 1e-6)
        assertEquals(2, stats.presetBreakdown.size)
        assertEquals(1, stats.seedBreakdown.size)
        assertEquals("SEED-SESAME", stats.seedBreakdown.first().sku)
        assertEquals(1, stats.recentSeries.size)
        assertTrue(stats.recentSeries.first().hasPhoto)

        // Empty DB stats response
        val emptyStats = BakeJsonCodec.parseStatsResponse(
            """{"total_bakes":0,"completed_bakes":0,"active_bakes":0,"total_loaves":0,"total_flour_grams":0,"total_dough_weight_grams":0,"avg_flour_grams":0.0,"avg_hydration_pct":0.0,"avg_prep_time_minutes":0.0,"total_photos":0,"flour_mix_totals":{"white_wheat_grams":0.0,"wholemeal_grams":0.0,"rye_grams":0.0,"spelt_grams":0.0,"seed_grams":0.0},"preset_breakdown":[],"seed_breakdown":[],"recent_series":[]}"""
        )
        assertEquals(0, emptyStats.totalBakes)
        assertTrue(emptyStats.recentSeries.isEmpty())
        assertTrue(emptyStats.presetBreakdown.isEmpty())
    }

    @Test
    fun q10TemperatureBulkScalingWeatherEstimationAndSyncPayload() {
        // 1. Baseline 22°C preserves exact 300m (5h00) bulk time
        val t22 = ScalingCalculator.timings(500, 1, 22.0)
        assertEquals(300, t22.bulkMinutes)
        assertEquals(22.0, t22.ambientTempC, 1e-6)

        // 2. Warmer shortens bulk monotonically, cooler lengthens bulk monotonically
        val t26 = ScalingCalculator.timings(500, 1, 26.0)
        val t18 = ScalingCalculator.timings(500, 1, 18.0)
        assertTrue("26°C bulk (${t26.bulkMinutes}m) should be faster than 22°C", t26.bulkMinutes in 205..225)
        assertTrue("18°C bulk (${t18.bulkMinutes}m) should be slower than 22°C", t18.bulkMinutes in 405..430)

        // Extreme clamping stays safe inside [150, 540] minutes
        val tExtremeHot = ScalingCalculator.timings(500, 1, 45.0)
        val tExtremeCold = ScalingCalculator.timings(500, 1, 2.0)
        assertEquals(ScalingCalculator.MAX_AMBIENT_TEMP_C, tExtremeHot.ambientTempC, 1e-6)
        assertEquals(ScalingCalculator.MIN_AMBIENT_TEMP_C, tExtremeCold.ambientTempC, 1e-6)
        assertTrue(tExtremeHot.bulkMinutes in ScalingCalculator.MIN_BULK_MINUTES..ScalingCalculator.MAX_BULK_MINUTES)
        assertTrue(tExtremeCold.bulkMinutes in ScalingCalculator.MIN_BULK_MINUTES..ScalingCalculator.MAX_BULK_MINUTES)

        // 3. 6 folds evenly scaled & strictly increasing at warm temp (26°C)
        val warmSteps = ScalingCalculator.scaledBulkSteps(500, 1, 26.0)
        assertEquals(7, warmSteps.size)
        assertEquals(t26.bulkMinutes, warmSteps.last().minutes)
        for (i in 1 until warmSteps.size) {
            assertTrue(warmSteps[i].minutes > warmSteps[i - 1].minutes)
        }

        // 4. Outdoor-to-kitchen estimation clamps realistically for cold winter & hot summer
        val winterEst = ScalingCalculator.estimateKitchenTempFromOutdoor(5.0)
        assertTrue("Winter outdoor 5°C should estimate heated kitchen 18–20°C, got $winterEst", winterEst in 18.0..20.0)
        assertEquals(21.0, ScalingCalculator.estimateKitchenTempFromOutdoor(21.0), 1e-6)
        val summerEst = ScalingCalculator.estimateKitchenTempFromOutdoor(32.0)
        assertTrue("Summer outdoor 32°C should moderate indoor kitchen to 28–30°C, got $summerEst", summerEst in 28.0..30.0)

        // 5. Open-Meteo pure-Kotlin JSON parser ignores current_units and extracts temperature_2m
        val openMeteoSample = """
            {"latitude":-37.68,"longitude":176.16,"current_units":{"time":"iso8601","interval":"seconds","temperature_2m":"°C"},"current":{"time":"2026-12-24T09:00","interval":900,"temperature_2m":23.4}}
        """.trimIndent()
        assertEquals(23.4, AmbientTemperatureRepository.parseOpenMeteoTemperatureC(openMeteoSample)!!, 1e-6)
        val negativeSample = """{"current":{"temperature_2m":-4.5}}"""
        assertEquals(-4.5, AmbientTemperatureRepository.parseOpenMeteoTemperatureC(negativeSample)!!, 1e-6)
        assertNull(AmbientTemperatureRepository.parseOpenMeteoTemperatureC("""{"current_units":{"temperature_2m":"°C"}}"""))

        // 6. BakeExtrasCodec round-trip & sync payload transmit ambient_temp_c
        val bake = BakeSession(id = "temp-bake", flourGrams = 500, loafCount = 1, ambientTempC = 25.5)
        val encoded = BakeExtrasCodec.encode(listOf(bake))
        val hydrated = BakeExtrasCodec.hydrate(listOf(BakeSession(id = "temp-bake")), encoded).first()
        assertEquals(25.5, hydrated.ambientTempC, 1e-6)

        val payload = BakeSyncFormatter.buildBakeRecord(hydrated, AppLanguage.EN, 1_700_000_000_000L)
        assertEquals(25.5, payload.ambientTempC!!, 1e-6)
        val json = BakeJsonCodec.encodeBakeRecord(payload)
        assertTrue(json.contains("\"ambient_temp_c\":25.5"))

        // 7. Flour mix (wholemeal/rye %) + hydration % refine bulk duration around Classic Country baseline
        assertEquals(1.0, ScalingCalculator.bulkMixFactor(FlourMixConfig.DEFAULT), 1e-6)
        val tartineBulk = ScalingCalculator.timings(500, 1, 22.0, FlourMixPreset.TARTINE_COUNTRY.toConfig()).bulkMinutes
        val ryeWheatBulk = ScalingCalculator.timings(500, 1, 22.0, FlourMixPreset.RYE_WHEAT.toConfig()).bulkMinutes
        val stiffWhite = FlourMixConfig(
            presetId = "custom",
            whiteWheatPct = 100,
            wholemealPct = 0,
            ryePct = 0,
            hydrationPct = 62.0
        )
        val wetHighRye = FlourMixConfig(
            presetId = "custom",
            whiteWheatPct = 30,
            wholemealPct = 30,
            ryePct = 40,
            hydrationPct = 82.0
        )
        val stiffWhiteBulk = ScalingCalculator.timings(500, 1, 22.0, stiffWhite).bulkMinutes
        val wetHighRyeBulk = ScalingCalculator.timings(500, 1, 22.0, wetHighRye).bulkMinutes

        assertTrue("Tartine 90/10 ($tartineBulk m) should ferment slightly slower than Classic (300m)", tartineBulk > 300)
        assertTrue("Rye & Wheat ($ryeWheatBulk m) should ferment faster than Classic (300m)", ryeWheatBulk < 300)
        assertTrue("Stiff 100% white ($stiffWhiteBulk m) should be slower than Tartine ($tartineBulk m)", stiffWhiteBulk > tartineBulk)
        assertTrue("Wet 40% rye ($wetHighRyeBulk m) should be faster than Rye & Wheat ($ryeWheatBulk m)", wetHighRyeBulk < ryeWheatBulk)

        val sessionRye = BakeSession(flourGrams = 500, loafCount = 1, ambientTempC = 22.0, flourMix = wetHighRye)
        assertEquals(wetHighRyeBulk, sessionRye.currentTimings().bulkMinutes)
        assertEquals(wetHighRyeBulk, sessionRye.scaledBulkSteps().last().minutes)
    }
}
