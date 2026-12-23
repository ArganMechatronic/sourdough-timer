package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val appContext = context.applicationContext
                val dataStore = SourdoughDataStore(appContext)
                val scheduler = AlarmScheduler(appContext)
                val nowMs = System.currentTimeMillis()

                val current = dataStore.getCurrentState()
                if (current.feedReminderEnabled) {
                    scheduler.scheduleFeedReminder(current, nowMs)
                } else {
                    scheduler.cancelFeedReminder()
                }

                val recoveredState = dataStore.updateState { state ->
                    val recoveredBakes = state.safeBakes.map { bake ->
                        recoverBakeAfterBoot(bake, nowMs)
                    }
                    state.copy(bakes = recoveredBakes)
                }

                scheduler.rescheduleAllBakes(recoveredState, nowMs)

                NotificationHelper.updateOngoingBakeNotification(
                    appContext,
                    buildOngoingBakeSummary(recoveredState, nowMs)
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun recoverBakeAfterBoot(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.status != TimerStatus.RUNNING || bake.startTimestamp == null) {
            return bake
        }
        return when (bake.bakeStage) {
            BakeStage.PREPARATION -> {
                val stageDurationMs = BakeAlarmTarget.AUTOLYSE_DURATION_MS
                val elapsedMs = bake.currentStageElapsedMs(nowMs)
                val targetId = BakeAlarmTarget.TARGET_ID_AUTOLYSE
                if (elapsedMs >= stageDurationMs) {
                    bake.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = bake.triggeredIds + targetId,
                        activeAlertId = if (targetId !in bake.checkedIds) targetId else bake.activeAlertId
                    )
                } else {
                    bake
                }
            }

            BakeStage.BULK_FERMENTATION -> {
                val bulkSteps = ScalingCalculator.scaledBulkSteps(
                    bake.flourGrams,
                    bake.loafCount,
                    bake.ambientTempC,
                    bake.flourMix
                )
                val bulkDurationMs = ScalingCalculator.scaledBulkDurationMs(
                    bake.flourGrams,
                    bake.loafCount,
                    bake.ambientTempC,
                    bake.flourMix
                )
                val elapsedMs = bake.currentStageElapsedMs(nowMs)
                val passedStepIds = bulkSteps
                    .filter { elapsedMs >= it.offsetMs }
                    .map { it.id }
                    .toSet()
                val mergedTriggered = bake.triggeredIds + passedStepIds
                if (elapsedMs >= bulkDurationMs) {
                    bake.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = bulkDurationMs,
                        triggeredIds = mergedTriggered
                    )
                } else {
                    bake.copy(triggeredIds = mergedTriggered)
                }
            }

            BakeStage.FIRST_SHAPING -> {
                val stageDurationMs = activeStageDurationMs(bake)
                val elapsedMs = bake.currentStageElapsedMs(nowMs)
                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (elapsedMs >= stageDurationMs) {
                    bake.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = bake.triggeredIds + targetId,
                        activeAlertId = if (targetId !in bake.checkedIds) targetId else bake.activeAlertId
                    )
                } else {
                    bake
                }
            }

            BakeStage.BAKING -> {
                val timings = bake.currentTimings()
                val stageDurationMs = timings.totalBakingDurationMs
                val elapsedMs = bake.currentStageElapsedMs(nowMs)
                val passedPhaseIds = OvenPhase.entries
                    .filter { elapsedMs >= timings.ovenPhaseEndOffsetMs(it) }
                    .map { BakeAlarmTarget.phaseTargetId(it) }
                    .toSet()
                val livePhase = timings.ovenPhaseAtElapsedMs(elapsedMs)
                val mergedTriggered = bake.triggeredIds + passedPhaseIds
                if (elapsedMs >= stageDurationMs) {
                    bake.copy(
                        ovenPhase = OvenPhase.UPSIDE_DOWN,
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = mergedTriggered,
                        activeAlertId = if (BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds) {
                            BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN
                        } else {
                            bake.activeAlertId
                        }
                    )
                } else {
                    bake.copy(
                        ovenPhase = livePhase,
                        triggeredIds = mergedTriggered
                    )
                }
            }

            BakeStage.COMPLETED -> {
                val stageDurationMs = activeStageDurationMs(bake)
                val elapsedMs = bake.currentStageElapsedMs(nowMs)
                val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                if (elapsedMs >= stageDurationMs) {
                    bake.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = bake.triggeredIds + targetId,
                        activeAlertId = if (targetId !in bake.checkedIds) targetId else bake.activeAlertId
                    )
                } else {
                    bake
                }
            }

            BakeStage.COLD_PROOF -> bake
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )
    }
}
