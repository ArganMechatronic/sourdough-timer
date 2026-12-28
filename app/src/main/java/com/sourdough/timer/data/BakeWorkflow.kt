package com.sourdough.timer.data

import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.i18n.Strings
import java.util.UUID
import kotlin.math.roundToInt

enum class BakeStage(val code: String) {
    PREPARATION("preparation"),
    BULK_FERMENTATION("bulk_fermentation"),
    FIRST_SHAPING("first_shaping"),
    COLD_PROOF("cold_proof"),
    BAKING("baking"),
    COMPLETED("completed");

    companion object {
        fun fromCode(code: String?): BakeStage = when (code) {
            "bulk_fermentation" -> BULK_FERMENTATION
            "first_shaping" -> FIRST_SHAPING
            "second_shaping", "cold_proof" -> COLD_PROOF
            "baking" -> BAKING
            "cooling", "completed" -> COMPLETED
            else -> PREPARATION
        }
    }
}

enum class OvenPhase(val code: String) {
    CLOSED("closed"),
    OPEN("open"),
    UPSIDE_DOWN("upside_down");

    fun nextPhase(): OvenPhase? = when (this) {
        CLOSED -> OPEN
        OPEN -> UPSIDE_DOWN
        UPSIDE_DOWN -> null
    }

    companion object {
        fun fromCode(code: String?): OvenPhase = when (code) {
            "open" -> OPEN
            "upside_down" -> UPSIDE_DOWN
            else -> CLOSED
        }
    }
}

sealed class BakeAlarmTarget(
    val id: Int,
    val requestCode: Int,
    val isFinalInStage: Boolean
) {
    /**
     * Only final stage milestones stop the running timer.
     * Oven phases CLOSED and OPEN automatically flow into the next phase so the bread
     * is never left inside a hot oven without a running timer.
     */
    val stopsTimerOnTrigger: Boolean
        get() = isFinalInStage

    val playsFinalChime: Boolean
        get() = isFinalInStage || this is OvenPhaseTarget

    val isOvenSafetyAlarm: Boolean
        get() = this is OvenPhaseTarget || this is OvenOvertimeTarget

    data class BulkStepTarget(val step: FermentationStep) : BakeAlarmTarget(
        id = step.id,
        requestCode = REQUEST_CODE_BASE + step.id,
        isFinalInStage = (step.id == FINAL_BULK_STEP_ID)
    )

    data class AutolyseTarget(val durationMinutes: Int = AUTOLYSE_MINUTES) : BakeAlarmTarget(
        id = TARGET_ID_AUTOLYSE,
        requestCode = REQUEST_CODE_BASE + TARGET_ID_AUTOLYSE,
        isFinalInStage = true
    )

    data class FirstShapingTarget(val durationMinutes: Int) : BakeAlarmTarget(
        id = TARGET_ID_FIRST_SHAPING,
        requestCode = REQUEST_CODE_BASE + TARGET_ID_FIRST_SHAPING,
        isFinalInStage = true
    )

    data class OvenPhaseTarget(
        val phase: OvenPhase,
        val durationMinutes: Int,
        val tempC: Int
    ) : BakeAlarmTarget(
        id = phaseTargetId(phase),
        requestCode = REQUEST_CODE_BASE + phaseTargetId(phase),
        isFinalInStage = (phase == OvenPhase.UPSIDE_DOWN)
    )

    data class OvenOvertimeTarget(
        val overtimeMinutes: Int = OVEN_OVERTIME_MINUTES
    ) : BakeAlarmTarget(
        id = TARGET_ID_OVEN_OVERTIME,
        requestCode = REQUEST_CODE_BASE + TARGET_ID_OVEN_OVERTIME,
        isFinalInStage = true
    )

    data class CoolingTarget(
        val durationMinutes: Int
    ) : BakeAlarmTarget(
        id = TARGET_ID_COOLING,
        requestCode = REQUEST_CODE_BASE + TARGET_ID_COOLING,
        isFinalInStage = true
    )

    fun offsetLabel(): String = when (this) {
        is BulkStepTarget -> step.offsetLabel
        is AutolyseTarget -> "+${durationMinutes}m"
        is FirstShapingTarget -> "+${durationMinutes}m"
        is OvenPhaseTarget -> "${durationMinutes}m • ${tempC}°C"
        is OvenOvertimeTarget -> "+${overtimeMinutes}m"
        is CoolingTarget -> "+${durationMinutes}m"
    }

    fun alertTitle(lang: AppLanguage, strings: AppStrings = Strings.forLang(lang)): String = when (this) {
        is BulkStepTarget -> if (step.id == FINAL_BULK_STEP_ID) {
            strings.alertFinalTitle
        } else {
            strings.alertStepTitle(step.name(lang))
        }
        is AutolyseTarget -> strings.alertAutolyseTitle
        is FirstShapingTarget -> strings.alertFirstShapingTitle
        is OvenPhaseTarget -> when (phase) {
            OvenPhase.CLOSED -> strings.alertOvenClosedTitle
            OvenPhase.OPEN -> strings.alertOvenOpenTitle
            OvenPhase.UPSIDE_DOWN -> strings.alertOvenUpsideDownTitle
        }
        is OvenOvertimeTarget -> strings.alertOvenOvertimeTitle
        is CoolingTarget -> strings.alertCoolingTitle
    }

    fun alertSubtitle(
        scheduledAtMs: Long,
        lang: AppLanguage,
        strings: AppStrings = Strings.forLang(lang)
    ): String {
        val clock = TimeFormatting.formatClock(scheduledAtMs)
        return when (this) {
            is BulkStepTarget -> strings.alertSub(step.offsetLabel, clock)
            is AutolyseTarget -> strings.alertAutolyseSub(durationMinutes, clock)
            is FirstShapingTarget -> strings.alertFirstShapingSub(durationMinutes, clock)
            is OvenPhaseTarget -> strings.alertOvenPhaseSub(durationMinutes, tempC, clock)
            is OvenOvertimeTarget -> strings.alertOvenOvertimeSub(overtimeMinutes, clock)
            is CoolingTarget -> strings.alertCoolingSub(durationMinutes, clock)
        }
    }

    companion object {
        const val REQUEST_CODE_BASE = 9000
        const val TARGET_ID_AUTOLYSE = 10
        const val AUTOLYSE_MINUTES = 20
        const val AUTOLYSE_DURATION_MS = AUTOLYSE_MINUTES * 60_000L
        const val TARGET_ID_FIRST_SHAPING = 11
        const val TARGET_ID_OVEN_CLOSED = 21
        const val TARGET_ID_OVEN_OPEN = 22
        const val TARGET_ID_OVEN_UPSIDE_DOWN = 23
        const val TARGET_ID_OVEN_OVERTIME = 24
        const val TARGET_ID_COOLING = 31
        const val OVEN_OVERTIME_MINUTES = 3
        const val OVEN_OVERTIME_DELAY_MS = OVEN_OVERTIME_MINUTES * 60_000L

        val ALL_ALARM_TARGET_IDS: List<Int> = (1..FINAL_BULK_STEP_ID) + listOf(
            TARGET_ID_AUTOLYSE,
            TARGET_ID_FIRST_SHAPING,
            TARGET_ID_OVEN_CLOSED,
            TARGET_ID_OVEN_OPEN,
            TARGET_ID_OVEN_UPSIDE_DOWN,
            TARGET_ID_OVEN_OVERTIME,
            TARGET_ID_COOLING
        )

        fun phaseTargetId(phase: OvenPhase): Int = when (phase) {
            OvenPhase.CLOSED -> TARGET_ID_OVEN_CLOSED
            OvenPhase.OPEN -> TARGET_ID_OVEN_OPEN
            OvenPhase.UPSIDE_DOWN -> TARGET_ID_OVEN_UPSIDE_DOWN
        }
    }
}

fun resolveAlarmTarget(
    targetId: Int,
    bake: BakeSession,
    nowMs: Long = System.currentTimeMillis()
): BakeAlarmTarget? {
    val timings = bake.currentTimings(nowMs)
    return when (targetId) {
        in 1..FINAL_BULK_STEP_ID -> {
            val step = bake.scaledBulkSteps(nowMs)
                .firstOrNull { it.id == targetId }
                ?: return null
            BakeAlarmTarget.BulkStepTarget(step)
        }
        BakeAlarmTarget.TARGET_ID_AUTOLYSE ->
            BakeAlarmTarget.AutolyseTarget()
        BakeAlarmTarget.TARGET_ID_FIRST_SHAPING ->
            BakeAlarmTarget.FirstShapingTarget(timings.firstShapingMinutes)
        BakeAlarmTarget.TARGET_ID_OVEN_CLOSED ->
            BakeAlarmTarget.OvenPhaseTarget(
                phase = OvenPhase.CLOSED,
                durationMinutes = timings.closedOvenMinutes,
                tempC = timings.closedOvenTempC
            )
        BakeAlarmTarget.TARGET_ID_OVEN_OPEN ->
            BakeAlarmTarget.OvenPhaseTarget(
                phase = OvenPhase.OPEN,
                durationMinutes = timings.openOvenMinutes,
                tempC = timings.openOvenTempC
            )
        BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN ->
            BakeAlarmTarget.OvenPhaseTarget(
                phase = OvenPhase.UPSIDE_DOWN,
                durationMinutes = timings.upsideDownMinutes,
                tempC = timings.upsideDownTempC
            )
        BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME ->
            BakeAlarmTarget.OvenOvertimeTarget()
        BakeAlarmTarget.TARGET_ID_COOLING ->
            BakeAlarmTarget.CoolingTarget(timings.coolingMinutes)
        else -> null
    }
}

fun resolveAlarmTarget(targetId: Int, state: SourdoughState): BakeAlarmTarget? =
    resolveAlarmTarget(targetId, state.activeBake)

fun isTargetValidForBake(target: BakeAlarmTarget, bake: BakeSession): Boolean = when (target) {
    is BakeAlarmTarget.BulkStepTarget -> bake.bakeStage == BakeStage.BULK_FERMENTATION
    is BakeAlarmTarget.AutolyseTarget -> bake.bakeStage == BakeStage.PREPARATION
    is BakeAlarmTarget.FirstShapingTarget -> bake.bakeStage == BakeStage.FIRST_SHAPING
    is BakeAlarmTarget.OvenPhaseTarget -> bake.bakeStage == BakeStage.BAKING
    is BakeAlarmTarget.OvenOvertimeTarget -> bake.bakeStage == BakeStage.BAKING
    is BakeAlarmTarget.CoolingTarget -> bake.bakeStage == BakeStage.COMPLETED
}

fun isTargetValidForState(target: BakeAlarmTarget, state: SourdoughState): Boolean =
    isTargetValidForBake(target, state.activeBake)

fun activeStageDurationMs(bake: BakeSession, nowMs: Long = System.currentTimeMillis()): Long {
    val timings = bake.currentTimings(nowMs)
    return when (bake.bakeStage) {
        BakeStage.PREPARATION -> BakeAlarmTarget.AUTOLYSE_DURATION_MS
        BakeStage.BULK_FERMENTATION -> timings.bulkDurationMs
        BakeStage.FIRST_SHAPING -> timings.firstShapingDurationMs
        BakeStage.BAKING -> timings.totalBakingDurationMs
        BakeStage.COMPLETED -> timings.coolingDurationMs
        BakeStage.COLD_PROOF -> 0L
    }
}

fun activeStageDurationMs(state: SourdoughState): Long =
    activeStageDurationMs(state.activeBake)

object BakeWorkflowTransitions {

    /**
     * Records an ambient temperature change on [bake]. If [bake] is in [BakeStage.BULK_FERMENTATION],
     * appends a stage-elapsed [TempSample] so historical fermentation progress is preserved
     * cleanly across pause/resume cycles and future forecast updates.
     */
    fun recordTemperatureChange(
        bake: BakeSession,
        newTempC: Double,
        nowMs: Long,
        newForecastPoints: List<HourlyTempForecast>? = null
    ): BakeSession {
        val clamped = ScalingCalculator.clampAmbientTempC(newTempC)
        val forecast = newForecastPoints ?: bake.forecastPoints
        if (bake.bakeStage != BakeStage.BULK_FERMENTATION) {
            return bake.copy(ambientTempC = clamped, forecastPoints = forecast)
        }
        val elapsedMs = bake.currentStageElapsedMs(nowMs).coerceAtLeast(0L)
        val baseSamples = if (bake.tempSamples.isEmpty() && elapsedMs > 0L) {
            listOf(TempSample(0L, bake.ambientTempC))
        } else {
            bake.tempSamples
        }
        val updatedSamples = (baseSamples.filter { it.elapsedMs != elapsedMs } + TempSample(elapsedMs, clamped))
            .sortedBy { it.elapsedMs }
        return bake.copy(
            ambientTempC = clamped,
            tempSamples = updatedSamples,
            forecastPoints = forecast
        )
    }

    /**
     * Canonical multi-loaf split helper with parent/batch UUID lineage:
     * ensures [source.serverUuid] is populated before setting [batchUuid] on both parent
     * and child and [parentBakeUuid] on the child loaf.
     */
    fun splitOneLoafToBaking(
        state: SourdoughState,
        bakeId: String,
        nowMs: Long
    ): SourdoughState? {
        val list = state.safeBakes
        if (list.size >= BakeSession.MAX_CONCURRENT_BAKES) return null
        val source = list.firstOrNull { it.id == bakeId } ?: return null
        if (source.bakeStage != BakeStage.COLD_PROOF || source.loafCount <= 1) return null

        val singleFlour = ScalingCalculator.clampFlourGrams(
            (source.flourGrams.toDouble() / source.loafCount).roundToInt()
        )
        val remainingFlour = ScalingCalculator.clampFlourGrams(
            (source.flourGrams - singleFlour).coerceAtLeast(ScalingCalculator.MIN_FLOUR_GRAMS)
        )
        val remainingLoaves = (source.loafCount - 1).coerceAtLeast(1)

        val ensuredParentUuid = source.serverUuid.trim().ifEmpty { UUID.randomUUID().toString() }
        val resolvedBatchUuid = source.batchUuid.trim().ifEmpty { ensuredParentUuid }

        val fridgeElapsed = source.fridgeElapsedMs(nowMs)
        val coldProofMin = (fridgeElapsed / 60_000L).toInt().coerceAtLeast(0)
        val nextSlot = BakeSession.allocateNextSlot(list)
        val childId = "bake-${UUID.randomUUID()}"

        val updatedSource = source.copy(
            flourGrams = remainingFlour,
            loafCount = remainingLoaves,
            serverUuid = ensuredParentUuid,
            batchUuid = resolvedBatchUuid
        )

        val childLoaf = BakeSession(
            id = childId,
            slot = nextSlot,
            name = source.name.trim(),
            createdAtMs = nowMs,
            flourGrams = singleFlour,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            fridgeStartTimestamp = null,
            accumulatedPrepMs = source.accumulatedPrepMs + fridgeElapsed,
            checkedIngredients = source.checkedIngredients,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null,
            serverUuid = UUID.randomUUID().toString(),
            syncStatus = BakeSyncStatus.IDLE,
            lastSyncError = null,
            flourMix = source.flourMix,
            localPhotoPath = null,
            photoSynced = false,
            completedFoldCount = source.completedFoldCount,
            autolyseActualMinutes = source.autolyseActualMinutes,
            bulkActualMinutes = source.bulkActualMinutes,
            coldProofActualMinutes = coldProofMin,
            bakeActualMinutes = 0,
            coolingActualMinutes = 0,
            ambientTempC = source.ambientTempC,
            ovenClosedDeltaMin = source.ovenClosedDeltaMin,
            ovenOpenDeltaMin = source.ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin = source.ovenUpsideDownDeltaMin,
            parentBakeUuid = ensuredParentUuid,
            batchUuid = resolvedBatchUuid,
            version = 1,
            shareWithFamily = source.shareWithFamily,
            lastUpdatedByName = source.lastUpdatedByName,
            tempSamples = source.tempSamples,
            forecastPoints = source.forecastPoints
        )

        val updatedList = list.map { if (it.id == source.id) updatedSource else it } + childLoaf
        return state.copy(
            bakes = updatedList,
            activeBakeId = childId
        )
    }
}
