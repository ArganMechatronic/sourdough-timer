package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TimerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext

        if (action == NotificationHelper.ACTION_DISMISS_FEED_REMINDER) {
            NotificationHelper.cancelFeedReminderNotification(appContext)
            return
        }

        val targetId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        val bakeIdExtra = intent.getStringExtra(NotificationHelper.EXTRA_BAKE_ID)

        if (action == NotificationHelper.ACTION_ACK_STEP ||
            action == NotificationHelper.ACTION_SILENCE_ALARM
        ) {
            AlarmPlaybackService.stop(appContext)
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = SourdoughDataStore(appContext)
                val nowMs = System.currentTimeMillis()
                when (action) {
                    NotificationHelper.ACTION_ACK_STEP -> {
                        val updated = dataStore.updateState { state ->
                            val targetBake = state.findBake(bakeIdExtra) ?: state.activeBake
                            if (targetId == BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN ||
                                targetId == BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
                            ) {
                                AlarmScheduler.cancelOvenOvertimeAlarm(appContext, targetBake.slot)
                            }
                            state.updateBake(targetBake.id) { bake ->
                                val newChecked = if (targetId > 0) bake.checkedIds + targetId else bake.checkedIds
                                bake.copy(
                                    checkedIds = newChecked,
                                    activeAlertId = null
                                )
                            }
                        }
                        NotificationHelper.updateOngoingBakeNotification(
                            appContext,
                            buildOngoingBakeSummary(updated, nowMs)
                        )
                    }
                    NotificationHelper.ACTION_SILENCE_ALARM -> {
                        dataStore.updateState { state ->
                            val targetBake = state.findBake(bakeIdExtra) ?: state.activeBake
                            state.updateBake(targetBake.id) { bake ->
                                bake.copy(activeAlertId = null)
                            }
                        }
                    }
                    NotificationHelper.ACTION_TOGGLE_PAUSE_FROM_NOTIF -> {
                        val hasExpected = intent.hasExtra(NotificationHelper.EXTRA_EXPECTED_RUNNING)
                        val expectedRunning = intent.getBooleanExtra(
                            NotificationHelper.EXTRA_EXPECTED_RUNNING,
                            false
                        )
                        val scheduler = AlarmScheduler(appContext)
                        var toggledBakeId: String? = null
                        val updated = dataStore.updateState { state ->
                            val targetBake = state.findBake(bakeIdExtra) ?: state.activeBake
                            toggledBakeId = targetBake.id
                            state.updateBake(targetBake.id) { bake ->
                                if (bake.bakeStage !in setOf(
                                        BakeStage.PREPARATION,
                                        BakeStage.BULK_FERMENTATION,
                                        BakeStage.FIRST_SHAPING,
                                        BakeStage.BAKING,
                                        BakeStage.COMPLETED
                                    )
                                ) {
                                    return@updateBake bake
                                }
                                val stageDurationMs = bake.currentStageDurationMs(nowMs)
                                when (bake.status) {
                                    TimerStatus.RUNNING -> {
                                        // Guard against accidental one-tap lock-screen pause while bread is in the oven
                                        if (bake.bakeStage == BakeStage.BAKING) return@updateBake bake
                                        if (hasExpected && !expectedRunning) return@updateBake bake
                                        val elapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, stageDurationMs)
                                        bake.copy(
                                            status = TimerStatus.PAUSED,
                                            pausedElapsedMs = elapsed
                                        )
                                    }
                                    TimerStatus.PAUSED -> {
                                        if (hasExpected && expectedRunning) return@updateBake bake
                                        val newStart = nowMs - bake.pausedElapsedMs
                                        bake.copy(
                                            status = TimerStatus.RUNNING,
                                            startTimestamp = newStart
                                        )
                                    }
                                    TimerStatus.IDLE, TimerStatus.FINISHED -> bake
                                }
                            }
                        }

                        val toggledBake = updated.findBake(toggledBakeId) ?: updated.activeBake
                        when (toggledBake.status) {
                            TimerStatus.RUNNING -> scheduler.scheduleAlarmsForBake(toggledBake, nowMs)
                            TimerStatus.PAUSED -> {
                                scheduler.cancelBakeAlarms(toggledBake.slot)
                                AlarmPlaybackService.stop(appContext)
                            }
                            TimerStatus.IDLE, TimerStatus.FINISHED -> Unit
                        }
                        NotificationHelper.updateOngoingBakeNotification(
                            appContext,
                            buildOngoingBakeSummary(updated, nowMs)
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
