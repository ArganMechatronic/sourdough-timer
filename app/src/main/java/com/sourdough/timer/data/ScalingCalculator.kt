package com.sourdough.timer.data

import java.util.Locale
import kotlin.math.roundToInt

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
    val singleLoafDoughWeightGrams: Int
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
    val coolingMinutes: Int = 60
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

object ScalingCalculator {

    const val MIN_FLOUR_GRAMS = 100
    const val MAX_FLOUR_GRAMS = 10_000
    const val DEFAULT_FLOUR_GRAMS = 500
    const val FLOUR_STEP_GRAMS = 50

    const val MIN_LOAF_COUNT = 1
    const val MAX_LOAF_COUNT = 20
    const val DEFAULT_LOAF_COUNT = 1

    val FLOUR_PRESETS = listOf(500, 600, 1000, 1500)

    fun clampFlourGrams(flourGrams: Int): Int =
        flourGrams.coerceIn(MIN_FLOUR_GRAMS, MAX_FLOUR_GRAMS)

    fun clampLoafCount(loafCount: Int): Int =
        loafCount.coerceIn(MIN_LOAF_COUNT, MAX_LOAF_COUNT)

    fun ingredients(flourGrams: Int, loafCount: Int = DEFAULT_LOAF_COUNT): ScaledIngredients {
        val clampedFlour = clampFlourGrams(flourGrams)
        val clampedLoaves = clampLoafCount(loafCount)
        val scaleFactor = clampedFlour / 500.0

        val whiteWheat = (230.0 * scaleFactor).roundToInt()
        val wholemeal = (230.0 * scaleFactor).roundToInt()
        val rye = (clampedFlour - whiteWheat - wholemeal).coerceAtLeast(0)

        val waterMin = (350.0 * scaleFactor).roundToInt()
        val waterMax = (370.0 * scaleFactor).roundToInt()
        val waterNominal = (360.0 * scaleFactor).roundToInt()
        val salt = (11.0 * scaleFactor).roundToInt()
        val activeStarter = (100.0 * scaleFactor).roundToInt()

        val morningStarterMin = (15.0 * scaleFactor).roundToInt()
        val morningStarterMax = (20.0 * scaleFactor).roundToInt()
        val morningWater = (50.0 * scaleFactor).roundToInt()
        val morningFlour = (50.0 * scaleFactor).roundToInt()

        val totalDoughWeight = (971.0 * scaleFactor).roundToInt()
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
            singleLoafDoughWeightGrams = singleLoafDoughWeight
        )
    }

    fun timings(flourGrams: Int, loafCount: Int = DEFAULT_LOAF_COUNT): ScaledTimings {
        val clampedFlour = clampFlourGrams(flourGrams)
        val clampedLoaves = clampLoafCount(loafCount)
        val singleLoafFlour = clampedFlour.toDouble() / clampedLoaves
        val loafWeightRatio = (singleLoafFlour / 500.0).coerceIn(0.5, 2.5)

        val bulkMinutes = (300 + ((loafWeightRatio - 1.0) * 20.0).roundToInt()).coerceIn(270, 360)
        val firstShapingMinutes = (20 + ((loafWeightRatio - 1.0) * 4.0).roundToInt()).coerceIn(15, 30)

        val closedOvenMinutes = (20.0 + (loafWeightRatio - 1.0) * 8.0).roundToInt().coerceIn(15, 32)
        val closedOvenTempC = if (loafWeightRatio >= 1.6) 250 else 260

        val openOvenMinutes = (20.0 + (loafWeightRatio - 1.0) * 10.0).roundToInt().coerceIn(15, 35)
        val openOvenTempC = if (loafWeightRatio >= 1.4) 230 else 240

        val upsideDownMinutes = (10.0 + (loafWeightRatio - 1.0) * 4.0).roundToInt().coerceIn(7, 15)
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
            coolingMinutes = coolingMinutes
        )
    }

    fun scaledBulkSteps(
        flourGrams: Int,
        loafCount: Int = DEFAULT_LOAF_COUNT
    ): List<FermentationStep> {
        val bulkMin = timings(flourGrams, loafCount).bulkMinutes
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
        loafCount: Int = DEFAULT_LOAF_COUNT
    ): Long = timings(flourGrams, loafCount).bulkDurationMs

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
    ): List<ScaledIngredientDisplay> {
        val ing = ingredients(flourGrams, loafCount)
        return listOf(
            ScaledIngredientDisplay(
                id = "flour",
                title = if (lang == AppLanguage.FR) {
                    "${ing.flourGrams}g de farine"
                } else {
                    "${ing.flourGrams}g flour"
                },
                detail = if (lang == AppLanguage.FR) {
                    "Recommandé : ${ing.whiteWheatGrams}g blé blanche, ${ing.wholemealGrams}g complète ou grand épeautre, ${ing.ryeGrams}g seigle"
                } else {
                    "Recommended: ${ing.whiteWheatGrams}g white wheat, ${ing.wholemealGrams}g wholemeal or spelt, ${ing.ryeGrams}g rye"
                }
            ),
            ScaledIngredientDisplay(
                id = "water",
                title = if (lang == AppLanguage.FR) {
                    "${ing.waterMinGrams} à ${ing.waterMaxGrams}g d'eau"
                } else {
                    "${ing.waterMinGrams} to ${ing.waterMaxGrams}g water"
                },
                detail = if (lang == AppLanguage.FR) {
                    "À température ambiante (base ${ing.waterNominalGrams}g)"
                } else {
                    "Room temperature (baseline ${ing.waterNominalGrams}g)"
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
    }

    fun scaledRecipeSteps(
        flourGrams: Int,
        loafCount: Int,
        lang: AppLanguage
    ): List<RecipeStep> {
        val ing = ingredients(flourGrams, loafCount)
        val tm = timings(flourGrams, loafCount)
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
                bodyFr = "Laissez fermenter $bulkLabel. Effectuez 6 séries de rabats environ toutes les $foldIntervalMin min pour renforcer le gluten jusqu'à la fin de fermentation.",
                bodyEn = "Let bulk ferment for $bulkLabel. Perform 6 sets of stretch & folds roughly every $foldIntervalMin min to build gluten strength until bulk fermentation completes."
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
