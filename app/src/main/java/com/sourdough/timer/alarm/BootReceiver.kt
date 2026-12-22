package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.BakeAlarmTarget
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

                val recoveredState = if (current.status == TimerStatus.RUNNING && current.startTimestamp != null) {
                    when (current.bakeStage) {
                        BakeStage.BULK_FERMENTATION -> {
                            val bulkSteps = ScalingCalculator.scaledBulkSteps(
                                current.flourGrams,
                                current.loafCount
                            )
                            val bulkDurationMs = ScalingCalculator.scaledBulkDurationMs(
                                current.flourGrams,
                                current.loafCount
                            )
                            val elapsedMs = current.currentStageElapsedMs(nowMs)
                            val passedStepIds = bulkSteps
                                .filter { elapsedMs >= it.offsetMs }
                                .map { it.id }
                                .toSet()

                            val updated = dataStore.updateState { state ->
                                val mergedTriggered = state.triggeredIds + passedStepIds
                                if (elapsedMs >= bulkDurationMs) {
                                    state.copy(
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = bulkDurationMs,
                                        triggeredIds = mergedTriggered
                                    )
                                } else {
                                    state.copy(triggeredIds = mergedTriggered)
                                }
                            }

                            if (updated.status == TimerStatus.RUNNING) {
                                scheduler.scheduleAlarmsForState(updated, nowMs)
                            }
                            updated
                        }

                        BakeStage.FIRST_SHAPING -> {
                            val stageDurationMs = activeStageDurationMs(current)
                            val elapsedMs = current.currentStageElapsedMs(nowMs)
                            val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                            val updated = if (elapsedMs >= stageDurationMs) {
                                dataStore.updateState { state ->
                                    state.copy(
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = stageDurationMs,
                                        triggeredIds = state.triggeredIds + targetId,
                                        activeAlertId = if (targetId !in state.checkedIds) targetId else state.activeAlertId
                                    )
                                }
                            } else {
                                current
                            }
                            if (updated.status == TimerStatus.RUNNING) {
                                scheduler.scheduleAlarmsForState(updated, nowMs)
                            }
                            updated
                        }

                        BakeStage.BAKING -> {
                            val timings = ScalingCalculator.timings(current.flourGrams, current.loafCount)
                            val stageDurationMs = timings.totalBakingDurationMs
                            val elapsedMs = current.currentStageElapsedMs(nowMs)
                            val passedPhaseIds = OvenPhase.entries
                                .filter { elapsedMs >= timings.ovenPhaseEndOffsetMs(it) }
                                .map { BakeAlarmTarget.phaseTargetId(it) }
                                .toSet()
                            val livePhase = timings.ovenPhaseAtElapsedMs(elapsedMs)
                            val updated = dataStore.updateState { state ->
                                val mergedTriggered = state.triggeredIds + passedPhaseIds
                                if (elapsedMs >= stageDurationMs) {
                                    state.copy(
                                        ovenPhase = OvenPhase.UPSIDE_DOWN,
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = stageDurationMs,
                                        triggeredIds = mergedTriggered,
                                        activeAlertId = if (BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in state.checkedIds) {
                                            BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN
                                        } else {
                                            state.activeAlertId
                                        }
                                    )
                                } else {
                                    state.copy(
                                        ovenPhase = livePhase,
                                        triggeredIds = mergedTriggered
                                    )
                                }
                            }
                            if (updated.status == TimerStatus.RUNNING ||
                                (updated.status == TimerStatus.FINISHED &&
                                    BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in updated.checkedIds)
                            ) {
                                scheduler.scheduleAlarmsForState(updated, nowMs)
                            }
                            updated
                        }

                        BakeStage.COOLING -> {
                            val stageDurationMs = activeStageDurationMs(current)
                            val elapsedMs = current.currentStageElapsedMs(nowMs)
                            val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                            val updated = if (elapsedMs >= stageDurationMs) {
                                dataStore.updateState { state ->
                                    state.copy(
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = stageDurationMs,
                                        triggeredIds = state.triggeredIds + targetId,
                                        activeAlertId = if (targetId !in state.checkedIds) targetId else state.activeAlertId
                                    )
                                }
                            } else {
                                current
                            }
                            if (updated.status == TimerStatus.RUNNING) {
                                scheduler.scheduleAlarmsForState(updated, nowMs)
                            }
                            updated
                        }

                        BakeStage.PREPARATION,
                        BakeStage.SECOND_SHAPING,
                        BakeStage.COLD_PROOF,
                        BakeStage.COMPLETED -> current
                    }
                } else {
                    current
                }

                NotificationHelper.updateOngoingBakeNotification(
                    appContext,
                    buildOngoingBakeSummary(recoveredState, nowMs)
                )
            } finally {
                pendingResult.finish()
            }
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
