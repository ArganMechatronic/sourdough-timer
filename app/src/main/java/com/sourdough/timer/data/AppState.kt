package com.sourdough.timer.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

enum class AppLanguage(val code: String) {
    FR("fr"),
    EN("en");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            val normalized = code?.trim()?.lowercase(Locale.ROOT)
            return if (normalized == "fr" ||
                normalized?.startsWith("fr-") == true ||
                normalized?.startsWith("fr_") == true
            ) {
                FR
            } else {
                EN
            }
        }

        fun fromLocale(locale: Locale = Locale.getDefault()): AppLanguage =
            if (locale.language.equals("fr", ignoreCase = true)) FR else EN
    }
}

enum class AppTab(val code: String) {
    RECIPE("recipe"),
    TIMER("timer");

    companion object {
        fun fromCode(code: String?): AppTab =
            if (code == "timer") TIMER else RECIPE
    }
}

enum class ThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    fun next(): ThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }

    companion object {
        fun fromCode(code: String?): ThemeMode = when (code) {
            "light" -> LIGHT
            "dark" -> DARK
            else -> SYSTEM
        }
    }
}

enum class TimerStatus(val code: String) {
    IDLE("idle"),
    RUNNING("running"),
    PAUSED("paused"),
    FINISHED("finished");

    companion object {
        fun fromCode(code: String?): TimerStatus = when (code) {
            "running" -> RUNNING
            "paused" -> PAUSED
            "finished" -> FINISHED
            else -> IDLE
        }
    }
}

data class FermentationStep(
    val id: Int,
    val minutes: Int,
    val offsetLabel: String,
    val nameFr: String,
    val nameEn: String
) {
    val offsetMs: Long get() = minutes * 60_000L

    fun name(lang: AppLanguage): String = when (lang) {
        AppLanguage.FR -> nameFr
        AppLanguage.EN -> nameEn
    }
}

data class IngredientItem(
    val id: String,
    val title: (Int, AppLanguage) -> String,
    val detail: (Int, AppLanguage) -> String
)

data class RecipeStep(
    val num: Int,
    val highlight: Boolean = false,
    val titleFr: String,
    val titleEn: String,
    val bodyFr: String,
    val bodyEn: String
) {
    fun title(lang: AppLanguage): String = if (lang == AppLanguage.FR) titleFr else titleEn
    fun body(lang: AppLanguage): String = if (lang == AppLanguage.FR) bodyFr else bodyEn
}

data class SourdoughState(
    val lang: AppLanguage = AppLanguage.EN,
    val activeTab: AppTab = AppTab.RECIPE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val christmasMode: Boolean = false,
    val muted: Boolean = false,
    val feedReminderEnabled: Boolean = true,
    val feedReminderHour: Int = 9,
    val feedReminderMinute: Int = 0,
    val alarmRingtoneUri: String? = null,
    val alarmRingtoneTitle: String? = null,
    val serverBaseUrl: String = DEFAULT_SERVER_BASE_URL,
    val bakes: List<BakeSession> = listOf(BakeSession()),
    val activeBakeId: String = BakeSession.DEFAULT_BAKE_ID,
    val authToken: String? = null,
    val authUser: AuthUserProfile? = null,
    val familyState: FamilyInfo? = null
) {
    /**
     * Convenience constructor preserving single-bake ergonomics for tests and defaults.
     */
    constructor(
        lang: AppLanguage = AppLanguage.EN,
        activeTab: AppTab = AppTab.RECIPE,
        themeMode: ThemeMode = ThemeMode.SYSTEM,
        christmasMode: Boolean = false,
        scale: Int = 1,
        flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
        loafCount: Int = ScalingCalculator.DEFAULT_LOAF_COUNT,
        bakeStage: BakeStage = BakeStage.PREPARATION,
        ovenPhase: OvenPhase = OvenPhase.CLOSED,
        fridgeStartTimestamp: Long? = null,
        accumulatedPrepMs: Long = 0L,
        checkedIngredients: Set<String> = emptySet(),
        status: TimerStatus = TimerStatus.IDLE,
        startTimestamp: Long? = null,
        pausedElapsedMs: Long = 0L,
        checkedIds: Set<Int> = emptySet(),
        triggeredIds: Set<Int> = emptySet(),
        activeAlertId: Int? = null,
        muted: Boolean = false,
        feedReminderEnabled: Boolean = true,
        feedReminderHour: Int = 9,
        feedReminderMinute: Int = 0,
        alarmRingtoneUri: String? = null,
        alarmRingtoneTitle: String? = null,
        serverBaseUrl: String = DEFAULT_SERVER_BASE_URL,
        flourMix: FlourMixConfig = FlourMixConfig.DEFAULT
    ) : this(
        lang = lang,
        activeTab = activeTab,
        themeMode = themeMode,
        christmasMode = christmasMode,
        muted = muted,
        feedReminderEnabled = feedReminderEnabled,
        feedReminderHour = feedReminderHour,
        feedReminderMinute = feedReminderMinute,
        alarmRingtoneUri = alarmRingtoneUri,
        alarmRingtoneTitle = alarmRingtoneTitle,
        serverBaseUrl = serverBaseUrl,
        bakes = listOf(
            BakeSession(
                id = BakeSession.DEFAULT_BAKE_ID,
                slot = 0,
                flourGrams = flourGrams,
                loafCount = if (loafCount == ScalingCalculator.DEFAULT_LOAF_COUNT && scale == 2) 2 else loafCount,
                bakeStage = bakeStage,
                ovenPhase = ovenPhase,
                fridgeStartTimestamp = fridgeStartTimestamp,
                accumulatedPrepMs = accumulatedPrepMs,
                checkedIngredients = checkedIngredients,
                status = status,
                startTimestamp = startTimestamp,
                pausedElapsedMs = pausedElapsedMs,
                checkedIds = checkedIds,
                triggeredIds = triggeredIds,
                activeAlertId = activeAlertId,
                flourMix = flourMix
            )
        ),
        activeBakeId = BakeSession.DEFAULT_BAKE_ID
    )

    val isSignedIn: Boolean
        get() = !authToken.isNullOrBlank() && authUser != null

    val safeBakes: List<BakeSession>
        get() = bakes.ifEmpty { listOf(BakeSession()) }

    val activeBake: BakeSession
        get() = safeBakes.firstOrNull { it.id == activeBakeId } ?: safeBakes.first()

    fun findBake(bakeId: String?): BakeSession? =
        if (bakeId.isNullOrBlank()) activeBake else safeBakes.firstOrNull { it.id == bakeId }

    fun updateBake(bakeId: String, transform: (BakeSession) -> BakeSession): SourdoughState {
        val list = safeBakes
        var changed = false
        val updated = list.map { b ->
            if (b.id == bakeId) {
                changed = true
                transform(b)
            } else {
                b
            }
        }
        return if (changed) copy(bakes = updated) else this
    }

    fun updateActiveBake(transform: (BakeSession) -> BakeSession): SourdoughState =
        updateBake(activeBake.id, transform)

    fun firstAlertingBake(): BakeSession? =
        safeBakes.firstOrNull { it.activeAlertId != null }

    // Delegated read-only accessors for the currently active bake
    val scale: Int get() = activeBake.scale
    val flourGrams: Int get() = activeBake.flourGrams
    val loafCount: Int get() = activeBake.loafCount
    val bakeStage: BakeStage get() = activeBake.bakeStage
    val ovenPhase: OvenPhase get() = activeBake.ovenPhase
    val fridgeStartTimestamp: Long? get() = activeBake.fridgeStartTimestamp
    val accumulatedPrepMs: Long get() = activeBake.accumulatedPrepMs
    val checkedIngredients: Set<String> get() = activeBake.checkedIngredients
    val status: TimerStatus get() = activeBake.status
    val startTimestamp: Long? get() = activeBake.startTimestamp
    val pausedElapsedMs: Long get() = activeBake.pausedElapsedMs
    val checkedIds: Set<Int> get() = activeBake.checkedIds
    val triggeredIds: Set<Int> get() = activeBake.triggeredIds
    val activeAlertId: Int? get() = activeBake.activeAlertId
    val flourMix: FlourMixConfig get() = activeBake.flourMix
    val ambientTempC: Double get() = activeBake.ambientTempC

    fun elapsedMs(nowMs: Long): Long = activeBake.elapsedMs(nowMs)
    fun effectiveStartTimestamp(nowMs: Long): Long = activeBake.effectiveStartTimestamp(nowMs)
    fun nextPendingStep(nowMs: Long): FermentationStep? = activeBake.nextPendingStep(nowMs)

    fun afterReset(nowMs: Long = System.currentTimeMillis()): SourdoughState =
        copy(activeTab = AppTab.RECIPE).updateActiveBake { it.afterReset(nowMs) }

    fun currentTimings(): ScaledTimings = activeBake.currentTimings()
    fun currentTimings(nowMs: Long): ScaledTimings = activeBake.currentTimings(nowMs)
    fun currentIngredients(): ScaledIngredients = activeBake.currentIngredients()
    fun scaledBulkSteps(): List<FermentationStep> = activeBake.scaledBulkSteps()
    fun scaledBulkSteps(nowMs: Long): List<FermentationStep> = activeBake.scaledBulkSteps(nowMs)
    fun currentStageDurationMs(): Long = activeBake.currentStageDurationMs()
    fun currentStageDurationMs(nowMs: Long): Long = activeBake.currentStageDurationMs(nowMs)
    fun fridgeElapsedMs(nowMs: Long): Long = activeBake.fridgeElapsedMs(nowMs)
    fun currentStageElapsedMs(nowMs: Long): Long = activeBake.currentStageElapsedMs(nowMs)
    fun nextPendingScaledStep(nowMs: Long): FermentationStep? = activeBake.nextPendingScaledStep(nowMs)
    fun totalBakePrepMs(nowMs: Long): Long = activeBake.totalBakePrepMs(nowMs)
    fun isScalingLocked(): Boolean = activeBake.isScalingLocked()
    fun currentOvenPhase(nowMs: Long): OvenPhase = activeBake.currentOvenPhase(nowMs)
    fun ovenOvertimeMs(nowMs: Long): Long = activeBake.ovenOvertimeMs(nowMs)
    fun currentOvenTarget(nowMs: Long = System.currentTimeMillis()): BakeAlarmTarget.OvenPhaseTarget =
        activeBake.currentOvenTarget(nowMs)
}

const val TOTAL_MINUTES = 300
const val TOTAL_MS = TOTAL_MINUTES * 60_000L
const val BULK_FOLD_COUNT = 6
const val FINAL_BULK_STEP_ID = BULK_FOLD_COUNT + 1

val FERMENTATION_STEPS: List<FermentationStep> = listOf(
    FermentationStep(1, 43, "+0h43", "Rabat 1", "Stretch & Fold 1"),
    FermentationStep(2, 86, "+1h26", "Rabat 2", "Stretch & Fold 2"),
    FermentationStep(3, 129, "+2h09", "Rabat 3", "Stretch & Fold 3"),
    FermentationStep(4, 171, "+2h51", "Rabat 4", "Stretch & Fold 4"),
    FermentationStep(5, 214, "+3h34", "Rabat 5", "Stretch & Fold 5"),
    FermentationStep(6, 257, "+4h17", "Rabat 6", "Stretch & Fold 6"),
    FermentationStep(FINAL_BULK_STEP_ID, 300, "+5h00", "Fin de fermentation", "End of Bulk Fermentation")
)

fun findStepById(stepId: Int): FermentationStep? =
    FERMENTATION_STEPS.firstOrNull { it.id == stepId }

val RECIPE_INGREDIENTS: List<IngredientItem> = listOf(
    IngredientItem(
        id = "flour",
        title = { m, lang ->
            if (lang == AppLanguage.FR) "${500 * m}g de farine" else "${500 * m}g flour"
        },
        detail = { m, lang ->
            if (lang == AppLanguage.FR) {
                "Recommandé : ${230 * m}g blé blanche, ${230 * m}g complète ou grand épeautre, ${40 * m}g seigle"
            } else {
                "Recommended: ${230 * m}g white wheat, ${230 * m}g wholemeal or spelt, ${40 * m}g rye"
            }
        }
    ),
    IngredientItem(
        id = "water",
        title = { m, lang ->
            if (lang == AppLanguage.FR) "${350 * m} à ${370 * m}g d'eau" else "${350 * m} to ${370 * m}g water"
        },
        detail = { _, lang ->
            if (lang == AppLanguage.FR) "À température ambiante" else "Room temperature"
        }
    ),
    IngredientItem(
        id = "salt",
        title = { m, lang ->
            if (lang == AppLanguage.FR) "${11 * m}g de sel" else "${11 * m}g salt"
        },
        detail = { _, lang ->
            if (lang == AppLanguage.FR) "Sel fin" else "Fine salt"
        }
    ),
    IngredientItem(
        id = "starter",
        title = { m, lang ->
            if (lang == AppLanguage.FR) "${100 * m}g de levain actif" else "${100 * m}g active sourdough starter"
        },
        detail = { m, lang ->
            if (lang == AppLanguage.FR) {
                "Préparé le matin même (${15 * m}-${20 * m}g levain mature + ${50 * m}g eau + ${50 * m}g farine)"
            } else {
                "Prepared the same morning (${15 * m}-${20 * m}g mature starter + ${50 * m}g water + ${50 * m}g flour)"
            }
        }
    )
)

val RECIPE_STEPS: List<RecipeStep> = listOf(
    RecipeStep(
        num = 1,
        titleFr = "Préparer le levain",
        titleEn = "Prepare the starter",
        bodyFr = "Mélangez 15-20g de levain mature avec 50g d'eau et 50g de farine (par pain). Laissez fermenter 4 à 5h jusqu'à ce qu'il atteigne son pic.",
        bodyEn = "Mix 15-20g mature starter with 50g water and 50g flour (per loaf). Let ferment for 4 to 5 hours until it reaches its peak."
    ),
    RecipeStep(
        num = 2,
        titleFr = "Mélanger la pâte (autolyse)",
        titleEn = "Mix the dough (autolyse)",
        bodyFr = "Mélangez la farine, l'eau et le sel jusqu'à obtenir une pâte homogène. Laissez reposer 15 à 30 minutes.",
        bodyEn = "Mix the flour, water, and salt until you get a homogeneous dough. Let rest for 15 to 30 minutes."
    ),
    RecipeStep(
        num = 3,
        titleFr = "Incorporer le levain",
        titleEn = "Add the starter",
        bodyFr = "Ajoutez les 100g de levain actif (par pain) à la pâte et mélangez bien.",
        bodyEn = "Add the 100g of active starter (per loaf) to the dough and mix thoroughly."
    ),
    RecipeStep(
        num = 4,
        highlight = true,
        titleFr = "Fermentation et rabats (5h)",
        titleEn = "Bulk fermentation & folds (5h)",
        bodyFr = "Laissez fermenter 5 heures. Effectuez 7 séries de rabats (plier la pâte sur elle-même) toutes les 40 minutes pour renforcer le gluten, jusqu'à la fin de fermentation à 5h.",
        bodyEn = "Let bulk ferment for 5 hours. Perform 7 sets of stretch & folds every 40 minutes to build gluten strength, until the end of bulk fermentation at 5h."
    ),
    RecipeStep(
        num = 5,
        titleFr = "Mise en forme",
        titleEn = "Shaping",
        bodyFr = "Façonnez la pâte, laissez reposer, puis répétez une seconde fois. Placez dans un banneton fariné à la farine de riz de préférence.",
        bodyEn = "Shape the dough into a round, let it rest, then shape a second time. Place in a floured banneton, preferably dusted with rice flour."
    ),
    RecipeStep(
        num = 6,
        titleFr = "Repos au froid",
        titleEn = "Cold proof",
        bodyFr = "Laissez reposer au réfrigérateur pour la nuit (8h à 24h).",
        bodyEn = "Rest in the refrigerator overnight (8 to 24 hours)."
    ),
    RecipeStep(
        num = 7,
        titleFr = "Cuisson",
        titleEn = "Baking",
        bodyFr = "Préchauffez le four à 260°C avec une cocotte à l'intérieur. Transférez le pâton, incisez le dessus, et cuisez 20 minutes à couvert. Retirez le couvercle et poursuivez 20 à 30 minutes à 240°C pour dorer.",
        bodyEn = "Preheat oven to 260°C with a Dutch oven inside. Transfer the dough, score the top, and bake 20 minutes covered. Remove the lid and bake 20 to 30 minutes more at 240°C until golden brown."
    ),
    RecipeStep(
        num = 8,
        titleFr = "Refroidissement",
        titleEn = "Cooling",
        bodyFr = "Laissez le pain refroidir sur une grille pendant au moins une heure avant de le déguster.",
        bodyEn = "Let the bread cool on a wire rack for at least 1 hour before slicing."
    )
)

object TimeFormatting {
    fun formatClock(timestampMs: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(timestampMs))
    }

    fun formatMMSS(ms: Long): String {
        val totalSec = ceil(ms.coerceAtLeast(0L) / 1000.0).toLong()
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return if (h > 0) {
            "%d:%02d:%02d".format(Locale.US, h, m, s)
        } else {
            "%02d:%02d".format(Locale.US, m, s)
        }
    }

    fun formatHMS(ms: Long): String {
        val totalSec = floor(ms.coerceAtLeast(0L) / 1000.0).toLong()
        val h = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "%dh %02dm %02ds".format(Locale.US, h, m, s)
    }
}
