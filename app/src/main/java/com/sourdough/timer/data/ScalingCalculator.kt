package com.sourdough.timer.data

import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class ScaledSeedItem(
    val sku: String,
    val bakerPct: Int,
    val grams: Int
)

data class ScaledIngredients(
    val flourGrams: Int,
    val loafCount: Int,
    val scaleFactor: Double,
    val whiteWheatGrams: Int,
    val wholemealGrams: Int,
    val ryeGrams: Int,
    val waterMinGrams: Int,
    val waterMaxGrams: Int,
    val waterNominalGrams: Int,
    val saltGrams: Int,
    val activeStarterGrams: Int,
    val morningMatureStarterMinGrams: Int,
    val morningMatureStarterMaxGrams: Int,
    val morningWaterGrams: Int,
    val morningFlourGrams: Int,
    val totalDoughWeightGrams: Int,
    val singleLoafDoughWeightGrams: Int,
    val flourMix: FlourMixConfig = FlourMixConfig.DEFAULT,
    val seedItems: List<ScaledSeedItem> = emptyList(),
    val totalSeedGrams: Int = 0,
    val hydrationPct: Double = flourMix.hydrationPct
)

data class ScaledTimings(
    val flourGrams: Int,
    val loafCount: Int,
    val singleLoafFlourGrams: Double,
    val loafWeightRatio: Double,
    val bulkMinutes: Int,
    val firstShapingMinutes: Int,
    val closedOvenMinutes: Int,
    val closedOvenTempC: Int,
    val openOvenMinutes: Int,
    val openOvenTempC: Int,
    val upsideDownMinutes: Int,
    val upsideDownTempC: Int,
    val coolingMinutes: Int = 60,
    val ambientTempC: Double = ScalingCalculator.DEFAULT_AMBIENT_TEMP_C
) {
    val bulkDurationMs: Long get() = bulkMinutes * 60_000L
    val firstShapingDurationMs: Long get() = firstShapingMinutes * 60_000L
    val totalBakingMinutes: Int get() = closedOvenMinutes + openOvenMinutes + upsideDownMinutes
    val totalBakingDurationMs: Long get() = totalBakingMinutes * 60_000L
    val coolingDurationMs: Long get() = coolingMinutes * 60_000L

    fun ovenDurationMinutes(phase: OvenPhase): Int = when (phase) {
        OvenPhase.CLOSED -> closedOvenMinutes
        OvenPhase.OPEN -> openOvenMinutes
        OvenPhase.UPSIDE_DOWN -> upsideDownMinutes
    }

    fun ovenDurationMs(phase: OvenPhase): Long = ovenDurationMinutes(phase) * 60_000L

    fun ovenPhaseStartOffsetMs(phase: OvenPhase): Long = when (phase) {
        OvenPhase.CLOSED -> 0L
        OvenPhase.OPEN -> closedOvenMinutes * 60_000L
        OvenPhase.UPSIDE_DOWN -> (closedOvenMinutes + openOvenMinutes) * 60_000L
    }

    fun ovenPhaseEndOffsetMs(phase: OvenPhase): Long =
        ovenPhaseStartOffsetMs(phase) + ovenDurationMs(phase)

    fun ovenPhaseAtElapsedMs(elapsedMs: Long): OvenPhase {
        val safeElapsed = elapsedMs.coerceAtLeast(0L)
        return when {
            safeElapsed < ovenPhaseEndOffsetMs(OvenPhase.CLOSED) -> OvenPhase.CLOSED
            safeElapsed < ovenPhaseEndOffsetMs(OvenPhase.OPEN) -> OvenPhase.OPEN
            else -> OvenPhase.UPSIDE_DOWN
        }
    }

    fun ovenTempC(phase: OvenPhase): Int = when (phase) {
        OvenPhase.CLOSED -> closedOvenTempC
        OvenPhase.OPEN -> openOvenTempC
        OvenPhase.UPSIDE_DOWN -> upsideDownTempC
    }
}

data class ScaledIngredientDisplay(
    val id: String,
    val title: String,
    val detail: String
)

data class DynamicBulkProjection(
    val totalBulkMinutes: Int,
    val remainingMs: Long,
    val accumulatedProgress: Double,
    val steps: List<FermentationStep>,
    val effectiveTempC: Double
) {
    val totalDurationMs: Long get() = totalBulkMinutes * 60_000L
}

object ScalingCalculator {

    const val MIN_FLOUR_GRAMS = 100
    const val MAX_FLOUR_GRAMS = 10_000
    const val DEFAULT_FLOUR_GRAMS = 500
    const val FLOUR_STEP_GRAMS = 50

    const val MIN_LOAF_COUNT = 1
    const val MAX_LOAF_COUNT = 20
    const val DEFAULT_LOAF_COUNT = 1

    const val DEFAULT_AMBIENT_TEMP_C = 22.0
    const val MIN_AMBIENT_TEMP_C = 14.0
    const val MAX_AMBIENT_TEMP_C = 32.0
    const val Q10_FERMENTATION = 2.3
    const val MIN_BULK_MINUTES = 150
    const val MAX_BULK_MINUTES = 540
    const val MIN_OVEN_PHASE_MINUTES = 1
    const val MAX_OVEN_PHASE_MINUTES = 60
    private const val REF_GRAIN_ACTIVITY = 46.0 * 0.7 + 8.0 * 2.8 // Classic Country (46% wholemeal, 8% rye)
    private const val REF_HYDRATION_PCT = 72.0

    val FLOUR_PRESETS = listOf(500, 600, 1000, 1500)

    /**
     * Multiplies bulk time by an enzymatic flour-blend & hydration factor anchored at 1.0
     * for Classic Country (46% white, 46% wholemeal, 8% rye, 72% hydration):
     * - Higher rye / wholemeal % accelerates fermentation (richer bran minerals & amylase)
     * - Higher effective hydration (excluding seed-soaker absorption) speeds up yeast mobility
     */
    fun bulkMixFactor(flourMix: FlourMixConfig): Double {
        val mix = flourMix.normalized()
        if (mix.isClassicCountryRatio() && mix.hydrationPct == REF_HYDRATION_PCT && mix.totalSeedPct == 0) {
            return 1.0
        }
        val grainActivity = mix.wholemealPct * 0.7 + mix.ryePct * 2.8
        val grainFactor = 1.0 - (grainActivity - REF_GRAIN_ACTIVITY) * 0.0018

        // Pre-soaked seeds absorb ~0.4% water per 1% seeds; adjust to effective dough hydration
        val effectiveHydration = mix.hydrationPct - mix.totalSeedPct * 0.4
        val hydrationFactor = 1.0 - (effectiveHydration - REF_HYDRATION_PCT) * 0.0075

        return (grainFactor * hydrationFactor).coerceIn(0.75, 1.25)
    }

    fun clampFlourGrams(flourGrams: Int): Int =
        flourGrams.coerceIn(MIN_FLOUR_GRAMS, MAX_FLOUR_GRAMS)

    fun clampLoafCount(loafCount: Int): Int =
        loafCount.coerceIn(MIN_LOAF_COUNT, MAX_LOAF_COUNT)

    fun clampAmbientTempC(tempC: Double): Double {
        if (!tempC.isFinite()) return DEFAULT_AMBIENT_TEMP_C
        val roundedHalf = (tempC * 2.0).roundToInt() / 2.0
        return roundedHalf.coerceIn(MIN_AMBIENT_TEMP_C, MAX_AMBIENT_TEMP_C)
    }

    fun singleLoafDoughWeightGrams(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT
    ): Int = ingredients(flourGrams, loafCount, flourMix).singleLoafDoughWeightGrams

    fun totalDoughWeightGrams(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT
    ): Int = ingredients(flourGrams, loafCount, flourMix).totalDoughWeightGrams

    /**
     * Converts a local outdoor air temperature into a realistic indoor kitchen estimate:
     * heated homes rarely drop below ~18°C in winter, track mild weather closely (18–24°C),
     * and stay slightly cooler than direct peak outdoor heat (>24°C).
     */
    fun estimateKitchenTempFromOutdoor(outdoorTempC: Double): Double {
        if (!outdoorTempC.isFinite()) return DEFAULT_AMBIENT_TEMP_C
        val estimated = when {
            outdoorTempC < 18.0 -> 18.0 + (outdoorTempC.coerceIn(0.0, 18.0) / 18.0) * 2.0
            outdoorTempC <= 24.0 -> outdoorTempC
            else -> 24.0 + (outdoorTempC - 24.0) * 0.65
        }
        return clampAmbientTempC(estimated.roundToInt().toDouble())
    }

    fun ingredients(flourGrams: Int, loafCount: Int = DEFAULT_LOAF_COUNT): ScaledIngredients =
        ingredients(flourGrams, loafCount, FlourMixConfig.DEFAULT)

    fun ingredients(
        flourGrams: Int,
        loafCount: Int,
        flourMix: FlourMixConfig
    ): ScaledIngredients {
        val clampedFlour = clampFlourGrams(flourGrams)
        val clampedLoaves = clampLoafCount(loafCount)
        val mix = flourMix.normalized()
        val scaleFactor = clampedFlour / 500.0

        val whiteWheat: Int
        val wholemeal: Int
        val rye: Int
        if (mix.isClassicCountryRatio()) {
            whiteWheat = (230.0 * scaleFactor).roundToInt()
            wholemeal = (230.0 * scaleFactor).roundToInt()
            rye = (clampedFlour - whiteWheat - wholemeal).coerceAtLeast(0)
        } else {
            wholemeal = (clampedFlour * mix.wholemealPct / 100.0).roundToInt().coerceIn(0, clampedFlour)
            rye = (clampedFlour * mix.ryePct / 100.0).roundToInt().coerceIn(0, clampedFlour - wholemeal)
            whiteWheat = (clampedFlour - wholemeal - rye).coerceAtLeast(0)
        }

        val seedItems = mix.seeds.mapNotNull { seed ->
            val grams = (clampedFlour * seed.bakerPct / 100.0).roundToInt()
            if (grams > 0) ScaledSeedItem(sku = seed.sku, bakerPct = seed.bakerPct, grams = grams) else null
        }
        val totalSeedGrams = seedItems.sumOf { it.grams }

        val waterNominal: Int
        val waterMin: Int
        val waterMax: Int
        if (mix.hydrationPct == 72.0) {
            waterMin = (350.0 * scaleFactor).roundToInt()
            waterMax = (370.0 * scaleFactor).roundToInt()
            waterNominal = (360.0 * scaleFactor).roundToInt()
        } else {
            waterNominal = (clampedFlour * mix.hydrationPct / 100.0).roundToInt()
            waterMin = (clampedFlour * ((mix.hydrationPct - 2.0).coerceAtLeast(40.0)) / 100.0).roundToInt()
            waterMax = (clampedFlour * ((mix.hydrationPct + 2.0).coerceAtMost(120.0)) / 100.0).roundToInt()
        }

        val salt = (11.0 * scaleFactor).roundToInt()
        val activeStarter = (100.0 * scaleFactor).roundToInt()

        val morningStarterMin = (15.0 * scaleFactor).roundToInt()
        val morningStarterMax = (20.0 * scaleFactor).roundToInt()
        val morningWater = (50.0 * scaleFactor).roundToInt()
        val morningFlour = (50.0 * scaleFactor).roundToInt()

        val totalDoughWeight = clampedFlour + waterNominal + salt + activeStarter + totalSeedGrams
        val singleLoafDoughWeight = (totalDoughWeight.toDouble() / clampedLoaves).roundToInt()

        return ScaledIngredients(
            flourGrams = clampedFlour,
            loafCount = clampedLoaves,
            scaleFactor = scaleFactor,
            whiteWheatGrams = whiteWheat,
            wholemealGrams = wholemeal,
            ryeGrams = rye,
            waterMinGrams = waterMin,
            waterMaxGrams = waterMax,
            waterNominalGrams = waterNominal,
            saltGrams = salt,
            activeStarterGrams = activeStarter,
            morningMatureStarterMinGrams = morningStarterMin,
            morningMatureStarterMaxGrams = morningStarterMax,
            morningWaterGrams = morningWater,
            morningFlourGrams = morningFlour,
            totalDoughWeightGrams = totalDoughWeight,
            singleLoafDoughWeightGrams = singleLoafDoughWeight,
            flourMix = mix,
            seedItems = seedItems,
            totalSeedGrams = totalSeedGrams,
            hydrationPct = mix.hydrationPct
        )
    }

    fun buildIngredientPayloads(
        flourGrams: Int,
        loafCount: Int,
        flourMix: FlourMixConfig
    ): List<BakeIngredientPayload> {
        val ing = ingredients(flourGrams, loafCount, flourMix)
        val mix = ing.flourMix
        val totalFlour = ing.flourGrams.coerceAtLeast(1).toDouble()
        val result = mutableListOf<BakeIngredientPayload>()

        if (ing.whiteWheatGrams > 0) {
            val pct = round2(ing.whiteWheatGrams * 100.0 / totalFlour)
            result += BakeIngredientPayload(
                sku = IngredientSkus.FLOUR_WHEAT_WHITE,
                category = "flour",
                name = "White Wheat Flour",
                grams = ing.whiteWheatGrams.toDouble(),
                bakersPct = pct,
                flourSharePct = mix.whiteWheatPct.toDouble()
            )
        }
        if (ing.wholemealGrams > 0) {
            val pct = round2(ing.wholemealGrams * 100.0 / totalFlour)
            result += BakeIngredientPayload(
                sku = IngredientSkus.FLOUR_WHEAT_WHOLEMEAL,
                category = "flour",
                name = "Wholemeal Wheat Flour",
                grams = ing.wholemealGrams.toDouble(),
                bakersPct = pct,
                flourSharePct = mix.wholemealPct.toDouble()
            )
        }
        if (ing.ryeGrams > 0) {
            val pct = round2(ing.ryeGrams * 100.0 / totalFlour)
            result += BakeIngredientPayload(
                sku = IngredientSkus.FLOUR_RYE_DARK,
                category = "flour",
                name = "Dark Rye Flour",
                grams = ing.ryeGrams.toDouble(),
                bakersPct = pct,
                flourSharePct = mix.ryePct.toDouble()
            )
        }
        for (seed in ing.seedItems) {
            val seedType = SeedType.fromSku(seed.sku) ?: continue
            result += BakeIngredientPayload(
                sku = seed.sku,
                category = "seed",
                name = seedType.nameEn,
                grams = seed.grams.toDouble(),
                bakersPct = round2(seed.bakerPct.toDouble()),
                flourSharePct = null
            )
        }
        result += BakeIngredientPayload(
            sku = IngredientSkus.WATER_ROOM,
            category = "liquid",
            name = "Water",
            grams = ing.waterNominalGrams.toDouble(),
            bakersPct = round2(ing.hydrationPct),
            flourSharePct = null
        )
        result += BakeIngredientPayload(
            sku = IngredientSkus.SALT_FINE,
            category = "salt",
            name = "Fine Salt",
            grams = ing.saltGrams.toDouble(),
            bakersPct = round2(ing.saltGrams * 100.0 / totalFlour),
            flourSharePct = null
        )
        result += BakeIngredientPayload(
            sku = IngredientSkus.STARTER_LEVAIN,
            category = "starter",
            name = "Active Sourdough Starter",
            grams = ing.activeStarterGrams.toDouble(),
            bakersPct = round2(ing.activeStarterGrams * 100.0 / totalFlour),
            flourSharePct = null
        )
        return result
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun timings(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        ambientTempC: Double = DEFAULT_AMBIENT_TEMP_C,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT,
        ovenClosedDeltaMin: Int = 0,
        ovenOpenDeltaMin: Int = 0,
        ovenUpsideDownDeltaMin: Int = 0
    ): ScaledTimings {
        val clampedFlour = clampFlourGrams(flourGrams)
        val clampedLoaves = clampLoafCount(loafCount)
        val clampedTemp = clampAmbientTempC(ambientTempC)
        val singleLoafFlour = clampedFlour.toDouble() / clampedLoaves
        val loafWeightRatio = (singleLoafFlour / 500.0).coerceIn(0.5, 2.5)

        val baseBulkMinutes = (300 + ((loafWeightRatio - 1.0) * 20.0).roundToInt()).coerceIn(270, 360)
        val mixFactor = bulkMixFactor(flourMix)
        val bulkMinutes = if (clampedTemp == DEFAULT_AMBIENT_TEMP_C && mixFactor == 1.0) {
            baseBulkMinutes
        } else {
            val tempFactor = Q10_FERMENTATION.pow((DEFAULT_AMBIENT_TEMP_C - clampedTemp) / 10.0)
            (baseBulkMinutes * tempFactor * mixFactor).roundToInt().coerceIn(MIN_BULK_MINUTES, MAX_BULK_MINUTES)
        }
        val firstShapingMinutes = (20 + ((loafWeightRatio - 1.0) * 4.0).roundToInt()).coerceIn(15, 30)

        val baseClosedOvenMinutes = (20.0 + (loafWeightRatio - 1.0) * 8.0).roundToInt().coerceIn(15, 32)
        val closedOvenMinutes = (baseClosedOvenMinutes + ovenClosedDeltaMin)
            .coerceIn(MIN_OVEN_PHASE_MINUTES, MAX_OVEN_PHASE_MINUTES)
        val closedOvenTempC = if (loafWeightRatio >= 1.6) 250 else 260

        val baseOpenOvenMinutes = (20.0 + (loafWeightRatio - 1.0) * 10.0).roundToInt().coerceIn(15, 35)
        val openOvenMinutes = (baseOpenOvenMinutes + ovenOpenDeltaMin)
            .coerceIn(MIN_OVEN_PHASE_MINUTES, MAX_OVEN_PHASE_MINUTES)
        val openOvenTempC = if (loafWeightRatio >= 1.4) 230 else 240

        val baseUpsideDownMinutes = (10.0 + (loafWeightRatio - 1.0) * 4.0).roundToInt().coerceIn(7, 15)
        val upsideDownMinutes = (baseUpsideDownMinutes + ovenUpsideDownDeltaMin)
            .coerceIn(MIN_OVEN_PHASE_MINUTES, MAX_OVEN_PHASE_MINUTES)
        val upsideDownTempC = if (loafWeightRatio >= 1.4) 220 else 230
        val coolingMinutes = (60.0 + (loafWeightRatio - 1.0) * 20.0).roundToInt().coerceIn(45, 90)

        return ScaledTimings(
            flourGrams = clampedFlour,
            loafCount = clampedLoaves,
            singleLoafFlourGrams = singleLoafFlour,
            loafWeightRatio = loafWeightRatio,
            bulkMinutes = bulkMinutes,
            firstShapingMinutes = firstShapingMinutes,
            closedOvenMinutes = closedOvenMinutes,
            closedOvenTempC = closedOvenTempC,
            openOvenMinutes = openOvenMinutes,
            openOvenTempC = openOvenTempC,
            upsideDownMinutes = upsideDownMinutes,
            upsideDownTempC = upsideDownTempC,
            coolingMinutes = coolingMinutes,
            ambientTempC = clampedTemp
        )
    }

    fun scaledBulkSteps(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        ambientTempC: Double = DEFAULT_AMBIENT_TEMP_C,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT
    ): List<FermentationStep> {
        val bulkMin = timings(flourGrams, loafCount, ambientTempC, flourMix).bulkMinutes
        val intervals = (BULK_FOLD_COUNT + 1).toDouble()
        return FERMENTATION_STEPS.map { base ->
            val scaledMin = if (base.id == FINAL_BULK_STEP_ID) {
                bulkMin
            } else {
                (bulkMin * base.id / intervals).roundToInt().coerceIn(1, bulkMin - 1)
            }
            base.copy(
                minutes = scaledMin,
                offsetLabel = formatOffsetLabel(scaledMin)
            )
        }
    }

    fun scaledBulkDurationMs(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        ambientTempC: Double = DEFAULT_AMBIENT_TEMP_C,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT
    ): Long = timings(flourGrams, loafCount, ambientTempC, flourMix).bulkDurationMs

    /**
     * Piecewise Q10 bulk fermentation projection:
     * - Past progress [0..elapsedMs] integrates [tempSamples] using stage-elapsed ms
     *   (immune to timer pause/resume wall-clock shifts).
     * - Future projection [nowMs..finish] integrates remaining progress across [forecastPoints],
     *   falling back to [currentTempC] beyond the forecast horizon or when forecast is empty.
     * - [bulkMixFactor] is applied exactly once inside [mixAdjusted22C], never double-counted.
     * - Checked/triggered steps preserve prior offsets; unchecked remaining folds are placed
     *   monotonically and safely clamped under temperature spikes.
     */
    fun projectDynamicBulk(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT,
        currentTempC: Double = DEFAULT_AMBIENT_TEMP_C,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT,
        tempSamples: List<TempSample> = emptyList(),
        forecastPoints: List<HourlyTempForecast> = emptyList(),
        elapsedMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
        checkedIds: Set<Int> = emptySet(),
        triggeredIds: Set<Int> = emptySet(),
        priorSteps: List<FermentationStep>? = null
    ): DynamicBulkProjection {
        val clampedFlour = clampFlourGrams(flourGrams)
        val clampedLoaves = clampLoafCount(loafCount)
        val clampedCurrentTemp = clampAmbientTempC(currentTempC)
        val singleLoafFlour = clampedFlour.toDouble() / clampedLoaves
        val loafWeightRatio = (singleLoafFlour / 500.0).coerceIn(0.5, 2.5)
        val baseRefBulkMinutes = (300 + ((loafWeightRatio - 1.0) * 20.0).roundToInt()).coerceIn(270, 360)
        val mixFactor = bulkMixFactor(flourMix)
        val mixAdjusted22C = (baseRefBulkMinutes * mixFactor).coerceIn(
            MIN_BULK_MINUTES.toDouble(),
            MAX_BULK_MINUTES.toDouble()
        )

        fun ratePerMin(tempC: Double): Double {
            val safeT = clampAmbientTempC(tempC)
            val q10Factor = Q10_FERMENTATION.pow((DEFAULT_AMBIENT_TEMP_C - safeT) / 10.0)
            return 1.0 / (mixAdjusted22C * q10Factor)
        }

        val safeElapsedMs = elapsedMs.coerceAtLeast(0L)
        val pastSamplesRaw = tempSamples
            .filter { it.elapsedMs in 0L..safeElapsedMs }
            .sortedBy { it.elapsedMs }
        val dedupedPast = mutableListOf<TempSample>()
        for (sample in pastSamplesRaw) {
            if (dedupedPast.isNotEmpty() && dedupedPast.last().elapsedMs == sample.elapsedMs) {
                dedupedPast[dedupedPast.lastIndex] = sample
            } else {
                dedupedPast += sample
            }
        }
        val pastSegments = when {
            dedupedPast.isEmpty() -> listOf(TempSample(0L, clampedCurrentTemp))
            dedupedPast.first().elapsedMs > 0L ->
                listOf(TempSample(0L, dedupedPast.first().tempC)) + dedupedPast
            else -> dedupedPast
        }

        var accumulatedProgress = 0.0
        var completionMsInPast: Long? = null
        if (safeElapsedMs > 0L) {
            for (i in pastSegments.indices) {
                val segStart = pastSegments[i].elapsedMs.coerceIn(0L, safeElapsedMs)
                val segEnd = if (i + 1 < pastSegments.size) {
                    pastSegments[i + 1].elapsedMs.coerceIn(segStart, safeElapsedMs)
                } else {
                    safeElapsedMs
                }
                val dtMin = (segEnd - segStart) / 60_000.0
                if (dtMin <= 0.0) continue
                val rate = ratePerMin(pastSegments[i].tempC)
                val segProgress = dtMin * rate
                if (completionMsInPast == null && accumulatedProgress + segProgress >= 1.0 && rate > 0.0) {
                    val rem = (1.0 - accumulatedProgress).coerceAtLeast(0.0)
                    completionMsInPast = segStart + ((rem / rate) * 60_000.0).roundToLong()
                }
                accumulatedProgress += segProgress
            }
        }

        val futureForecast = forecastPoints
            .filter { it.epochMs >= nowMs }
            .sortedBy { it.epochMs }

        fun msToReachProgress(targetProgress: Double): Long {
            if (targetProgress <= accumulatedProgress) return 0L
            var needed = targetProgress - accumulatedProgress
            var futureMs = 0L

            if (futureForecast.isNotEmpty()) {
                val firstEpoch = futureForecast.first().epochMs
                if (firstEpoch > nowMs) {
                    val leadMs = firstEpoch - nowMs
                    val leadMin = leadMs / 60_000.0
                    val leadRate = ratePerMin(clampedCurrentTemp)
                    val leadCap = leadMin * leadRate
                    if (needed <= leadCap) {
                        return futureMs + ((needed / leadRate) * 60_000.0).roundToLong()
                    }
                    needed -= leadCap
                    futureMs += leadMs
                }

                for (i in futureForecast.indices) {
                    val segStart = futureForecast[i].epochMs
                    val segEnd = if (i + 1 < futureForecast.size) {
                        futureForecast[i + 1].epochMs.coerceAtLeast(segStart)
                    } else {
                        segStart + 3_600_000L
                    }
                    val segMs = (segEnd - segStart).coerceAtLeast(0L)
                    if (segMs <= 0L) continue
                    val segMin = segMs / 60_000.0
                    val segRate = ratePerMin(futureForecast[i].kitchenTempC)
                    val segCap = segMin * segRate
                    if (needed <= segCap) {
                        return futureMs + ((needed / segRate) * 60_000.0).roundToLong()
                    }
                    needed -= segCap
                    futureMs += segMs
                }
            }

            val tailRate = ratePerMin(clampedCurrentTemp)
            return futureMs + ((needed / tailRate) * 60_000.0).roundToLong()
        }

        val remainingMs = msToReachProgress(1.0)
        val rawTotalMs = if (accumulatedProgress >= 1.0 && completionMsInPast != null) {
            completionMsInPast
        } else {
            safeElapsedMs + remainingMs
        }
        val totalBulkMinutes = (rawTotalMs / 60_000.0)
            .roundToInt()
            .coerceIn(MIN_BULK_MINUTES, MAX_BULK_MINUTES)
        val clampedTotalMs = totalBulkMinutes * 60_000L
        val wasDurationClamped = (accumulatedProgress < 1.0) &&
            (rawTotalMs < MIN_BULK_MINUTES * 60_000L || rawTotalMs > MAX_BULK_MINUTES * 60_000L)
        val futureScale = if (wasDurationClamped && remainingMs > 0L) {
            (clampedTotalMs - safeElapsedMs).coerceAtLeast(0L).toDouble() / remainingMs.toDouble()
        } else {
            1.0
        }

        fun pastMsForProgress(targetProgress: Double): Long? {
            if (safeElapsedMs <= 0L || targetProgress <= 0.0) return null
            var acc = 0.0
            for (i in pastSegments.indices) {
                val segStart = pastSegments[i].elapsedMs.coerceIn(0L, safeElapsedMs)
                val segEnd = if (i + 1 < pastSegments.size) {
                    pastSegments[i + 1].elapsedMs.coerceIn(segStart, safeElapsedMs)
                } else {
                    safeElapsedMs
                }
                val dtMin = (segEnd - segStart) / 60_000.0
                if (dtMin <= 0.0) continue
                val rate = ratePerMin(pastSegments[i].tempC)
                val segProg = dtMin * rate
                if (acc + segProg >= targetProgress && rate > 0.0) {
                    val rem = (targetProgress - acc).coerceAtLeast(0.0)
                    return segStart + ((rem / rate) * 60_000.0).roundToLong()
                }
                acc += segProg
            }
            return null
        }

        fun projectedTargetMs(targetProgress: Double): Long {
            return if (targetProgress <= accumulatedProgress) {
                safeElapsedMs
            } else {
                safeElapsedMs + (msToReachProgress(targetProgress) * futureScale).roundToLong()
            }
        }

        val intervals = (BULK_FOLD_COUNT + 1).toDouble()
        var prevMin = 0
        val steps = FERMENTATION_STEPS.map { base ->
            val stepMinutes = when {
                base.id == FINAL_BULK_STEP_ID -> totalBulkMinutes
                base.id in checkedIds || base.id in triggeredIds -> {
                    val rawPreserved = if (priorSteps != null) {
                        priorSteps.firstOrNull { it.id == base.id }?.minutes
                    } else {
                        pastMsForProgress(base.id / intervals)?.let { (it / 60_000.0).roundToInt() }
                            ?: (projectedTargetMs(base.id / intervals) / 60_000.0).roundToInt()
                    } ?: base.minutes
                    val minBound = prevMin.coerceAtMost(totalBulkMinutes)
                    val clampedPreserved = rawPreserved.coerceIn(minBound, totalBulkMinutes)
                    prevMin = clampedPreserved
                    clampedPreserved
                }
                else -> {
                    val targetP = base.id / intervals
                    val targetMs = projectedTargetMs(targetP)
                    val rawMin = (targetMs / 60_000.0).roundToInt()
                    val minBound = minOf(prevMin + 1, totalBulkMinutes)
                    val clampedMin = rawMin.coerceIn(minBound, totalBulkMinutes)
                    prevMin = clampedMin
                    clampedMin
                }
            }
            base.copy(
                minutes = stepMinutes,
                offsetLabel = formatOffsetLabel(stepMinutes)
            )
        }

        return DynamicBulkProjection(
            totalBulkMinutes = totalBulkMinutes,
            remainingMs = remainingMs,
            accumulatedProgress = accumulatedProgress,
            steps = steps,
            effectiveTempC = clampedCurrentTemp
        )
    }

    fun formatOffsetLabel(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return "+%dh%02d".format(Locale.US, h, m)
    }

    fun formatDurationCompact(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h${"%02d".format(Locale.US, m)}"
            h > 0 -> "${h}h00"
            else -> "${m} min"
        }
    }

    fun scaledIngredientsList(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage
    ): List<ScaledIngredientDisplay> = scaledIngredientsList(
        flourGrams = flourGrams,
        loafCount = loafCount,
        lang = lang,
        flourMix = FlourMixConfig.DEFAULT
    )

    fun scaledIngredientsList(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage,
        flourMix: FlourMixConfig
    ): List<ScaledIngredientDisplay> {
        val ing = ingredients(flourGrams, loafCount, flourMix)
        val mix = ing.flourMix
        val flourDetail = if (lang == AppLanguage.FR) {
            val parts = buildList {
                if (ing.whiteWheatGrams > 0) add("${ing.whiteWheatGrams}g blé blanche (${mix.whiteWheatPct}%)")
                if (ing.wholemealGrams > 0) add("${ing.wholemealGrams}g complète (${mix.wholemealPct}%)")
                if (ing.ryeGrams > 0) add("${ing.ryeGrams}g seigle (${mix.ryePct}%)")
            }
            if (mix.isClassicCountryRatio()) {
                "Recommandé : ${ing.whiteWheatGrams}g blé blanche, ${ing.wholemealGrams}g complète ou grand épeautre, ${ing.ryeGrams}g seigle"
            } else {
                parts.joinToString(", ")
            }
        } else {
            val parts = buildList {
                if (ing.whiteWheatGrams > 0) add("${ing.whiteWheatGrams}g white wheat (${mix.whiteWheatPct}%)")
                if (ing.wholemealGrams > 0) add("${ing.wholemealGrams}g wholemeal (${mix.wholemealPct}%)")
                if (ing.ryeGrams > 0) add("${ing.ryeGrams}g rye (${mix.ryePct}%)")
            }
            if (mix.isClassicCountryRatio()) {
                "Recommended: ${ing.whiteWheatGrams}g white wheat, ${ing.wholemealGrams}g wholemeal or spelt, ${ing.ryeGrams}g rye"
            } else {
                parts.joinToString(", ")
            }
        }

        val items = mutableListOf(
            ScaledIngredientDisplay(
                id = "flour",
                title = if (lang == AppLanguage.FR) {
                    "${ing.flourGrams}g de farine"
                } else {
                    "${ing.flourGrams}g flour"
                },
                detail = flourDetail
            )
        )

        if (ing.totalSeedGrams > 0) {
            val seedBreakdown = ing.seedItems.joinToString(", ") { item ->
                val label = SeedType.fromSku(item.sku)?.label(lang) ?: item.sku
                "${item.grams}g $label"
            }
            items += ScaledIngredientDisplay(
                id = "seeds",
                title = if (lang == AppLanguage.FR) {
                    "${ing.totalSeedGrams}g de graines"
                } else {
                    "${ing.totalSeedGrams}g seeds"
                },
                detail = if (lang == AppLanguage.FR) {
                    "$seedBreakdown — tremper 1:1 dans de l'eau tiède avant d'incorporer"
                } else {
                    "$seedBreakdown — soak 1:1 in warm water before folding in"
                }
            )
        }

        items += listOf(
            ScaledIngredientDisplay(
                id = "water",
                title = if (lang == AppLanguage.FR) {
                    "${ing.waterMinGrams} à ${ing.waterMaxGrams}g d'eau"
                } else {
                    "${ing.waterMinGrams} to ${ing.waterMaxGrams}g water"
                },
                detail = if (lang == AppLanguage.FR) {
                    "À température ambiante (base ${ing.waterNominalGrams}g • ${formatHydrationLabel(ing.hydrationPct)}%)"
                } else {
                    "Room temperature (baseline ${ing.waterNominalGrams}g • ${formatHydrationLabel(ing.hydrationPct)}%)"
                }
            ),
            ScaledIngredientDisplay(
                id = "salt",
                title = if (lang == AppLanguage.FR) {
                    "${ing.saltGrams}g de sel"
                } else {
                    "${ing.saltGrams}g salt"
                },
                detail = if (lang == AppLanguage.FR) "Sel fin" else "Fine salt"
            ),
            ScaledIngredientDisplay(
                id = "starter",
                title = if (lang == AppLanguage.FR) {
                    "${ing.activeStarterGrams}g de levain actif"
                } else {
                    "${ing.activeStarterGrams}g active sourdough starter"
                },
                detail = if (lang == AppLanguage.FR) {
                    "Préparé le matin même (${ing.morningMatureStarterMinGrams}-${ing.morningMatureStarterMaxGrams}g levain mature + ${ing.morningWaterGrams}g eau + ${ing.morningFlourGrams}g farine)"
                } else {
                    "Prepared the same morning (${ing.morningMatureStarterMinGrams}-${ing.morningMatureStarterMaxGrams}g mature starter + ${ing.morningWaterGrams}g water + ${ing.morningFlourGrams}g flour)"
                }
            )
        )
        return items
    }

    private fun formatHydrationLabel(hydrationPct: Double): String {
        val rounded = (hydrationPct * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    fun scaledRecipeSteps(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage
    ): List<RecipeStep> = scaledRecipeSteps(
        flourGrams = flourGrams,
        loafCount = loafCount,
        lang = lang,
        flourMix = FlourMixConfig.DEFAULT
    )

    fun scaledRecipeSteps(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage,
        flourMix: FlourMixConfig,
        ambientTempC: Double = DEFAULT_AMBIENT_TEMP_C
    ): List<RecipeStep> {
        val ing = ingredients(flourGrams, loafCount, flourMix)
        val tm = timings(flourGrams, loafCount, ambientTempC, flourMix)
        val bulkLabel = formatDurationCompact(tm.bulkMinutes)
        val foldIntervalMin = (tm.bulkMinutes / (BULK_FOLD_COUNT + 1).toDouble()).roundToInt()

        val divideNoteFr = if (ing.loafCount > 1) {
            " Divisez d'abord la pâte en ${ing.loafCount} pâtons d'environ ${ing.singleLoafDoughWeightGrams}g."
        } else {
            ""
        }
        val divideNoteEn = if (ing.loafCount > 1) {
            " First divide the dough into ${ing.loafCount} pieces of about ${ing.singleLoafDoughWeightGrams}g each."
        } else {
            ""
        }

        val multiLoafBakeFr = if (ing.loafCount > 1) {
            " Pour ${ing.loafCount} pains (~${ing.singleLoafDoughWeightGrams}g chacun), cuisez en fournées successives ou avec plusieurs cocottes."
        } else {
            ""
        }
        val multiLoafBakeEn = if (ing.loafCount > 1) {
            " For ${ing.loafCount} loaves (~${ing.singleLoafDoughWeightGrams}g each), bake sequentially or side-by-side in separate Dutch ovens."
        } else {
            ""
        }

        val seedNoteFr = if (ing.totalSeedGrams > 0) {
            " Incorporez les ${ing.totalSeedGrams}g de graines préalablement trempées (1:1 eau tiède) lors du 2e rabat ou par lamination."
        } else {
            ""
        }
        val seedNoteEn = if (ing.totalSeedGrams > 0) {
            " Fold or laminate in the ${ing.totalSeedGrams}g of pre-soaked seeds (1:1 warm water) during the 2nd fold."
        } else {
            ""
        }

        return listOf(
            RecipeStep(
                num = 1,
                titleFr = "Préparer le levain",
                titleEn = "Prepare the starter",
                bodyFr = "Mélangez ${ing.morningMatureStarterMinGrams}-${ing.morningMatureStarterMaxGrams}g de levain mature avec ${ing.morningWaterGrams}g d'eau et ${ing.morningFlourGrams}g de farine (pour ${ing.flourGrams}g de farine totale). Laissez fermenter 4 à 5h jusqu'au pic.",
                bodyEn = "Mix ${ing.morningMatureStarterMinGrams}-${ing.morningMatureStarterMaxGrams}g mature starter with ${ing.morningWaterGrams}g water and ${ing.morningFlourGrams}g flour (scaled for ${ing.flourGrams}g total flour). Let ferment 4 to 5 hours until peak."
            ),
            RecipeStep(
                num = 2,
                titleFr = "Mélanger la pâte (autolyse)",
                titleEn = "Mix the dough (autolyse)",
                bodyFr = "Mélangez ${ing.flourGrams}g de farine, ${ing.waterMinGrams}-${ing.waterMaxGrams}g d'eau et ${ing.saltGrams}g de sel jusqu'à obtenir une pâte homogène. Laissez reposer 15 à 30 minutes.",
                bodyEn = "Mix ${ing.flourGrams}g flour, ${ing.waterMinGrams}-${ing.waterMaxGrams}g water, and ${ing.saltGrams}g salt until homogeneous. Let rest 15 to 30 minutes."
            ),
            RecipeStep(
                num = 3,
                titleFr = "Incorporer le levain",
                titleEn = "Add the starter",
                bodyFr = "Ajoutez les ${ing.activeStarterGrams}g de levain actif à la pâte et mélangez soigneusement.",
                bodyEn = "Add the ${ing.activeStarterGrams}g of active starter to the dough and mix thoroughly."
            ),
            RecipeStep(
                num = 4,
                highlight = true,
                titleFr = "Fermentation et rabats ($bulkLabel)",
                titleEn = "Bulk fermentation & folds ($bulkLabel)",
                bodyFr = "Laissez fermenter $bulkLabel. Effectuez 6 séries de rabats environ toutes les $foldIntervalMin min pour renforcer le gluten jusqu'à la fin de fermentation.$seedNoteFr",
                bodyEn = "Let bulk ferment for $bulkLabel. Perform 6 sets of stretch & folds roughly every $foldIntervalMin min to build gluten strength until bulk fermentation completes.$seedNoteEn"
            ),
            RecipeStep(
                num = 5,
                titleFr = "Façonnage en 2 étapes (${tm.firstShapingMinutes} min + banneton)",
                titleEn = "2-step shaping (${tm.firstShapingMinutes} min + banneton)",
                bodyFr = "1) Façonnage :$divideNoteFr façonnez la pâte, couvrez et laissez reposer ${tm.firstShapingMinutes} minutes. 2) Banneton : façonnez en tension et placez dans un banneton fariné à la farine de riz de préférence.",
                bodyEn = "1) Shaping:$divideNoteEn shape into a tight round, cover, and rest ${tm.firstShapingMinutes} minutes. 2) Banneton: shape with surface tension and place into a floured banneton, rice flour preferred."
            ),
            RecipeStep(
                num = 6,
                titleFr = "Repos au froid (chronomètre 8h–24h)",
                titleEn = "Cold proof (8h–24h chronometer)",
                bodyFr = "Placez au réfrigérateur et lancez le chronomètre frigo. Visez une fenêtre recommandée de 8h à 24h avant d'enfourner.",
                bodyEn = "Place in the refrigerator and start the fridge chronometer. Aim for the recommended 8h to 24h cold-proof window before baking."
            ),
            RecipeStep(
                num = 7,
                titleFr = "Cuisson en 3 phases (${tm.closedOvenMinutes}+${tm.openOvenMinutes}+${tm.upsideDownMinutes} min)",
                titleEn = "3-phase baking (${tm.closedOvenMinutes}+${tm.openOvenMinutes}+${tm.upsideDownMinutes} min)",
                bodyFr = "Préchauffez à ${tm.closedOvenTempC}°C avec la cocotte. 1) ${tm.closedOvenMinutes} min cocotte fermée à ${tm.closedOvenTempC}°C. 2) ${tm.openOvenMinutes} min cocotte ouverte à ${tm.openOvenTempC}°C. 3) ${tm.upsideDownMinutes} min pain retourné à l'envers à ${tm.upsideDownTempC}°C pour croustiller le dessous.$multiLoafBakeFr",
                bodyEn = "Preheat oven with Dutch oven to ${tm.closedOvenTempC}°C. 1) ${tm.closedOvenMinutes} min covered at ${tm.closedOvenTempC}°C. 2) ${tm.openOvenMinutes} min uncovered at ${tm.openOvenTempC}°C. 3) ${tm.upsideDownMinutes} min upside down at ${tm.upsideDownTempC}°C to crisp the bottom.$multiLoafBakeEn"
            ),
            RecipeStep(
                num = 8,
                titleFr = "Refroidissement",
                titleEn = "Cooling",
                bodyFr = "Laissez refroidir sur une grille pendant au moins 1 heure avant de trancher.",
                bodyEn = "Let cool on a wire rack for at least 1 hour before slicing."
            )
        )
    }
}
