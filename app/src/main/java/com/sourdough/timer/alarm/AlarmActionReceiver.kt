package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TOTAL_MS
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

        val stepId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)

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
                            val newChecked = if (stepId > 0) state.checkedIds + stepId else state.checkedIds
                            state.copy(
                                checkedIds = newChecked,
                                activeAlertId = null
                            )
                        }
                        NotificationHelper.updateOngoingBakeNotification(
                            appContext,
                            buildOngoingBakeSummary(updated, nowMs)
                        )
                    }
                    NotificationHelper.ACTION_SILENCE_ALARM -> {
                        dataStore.updateState { state ->
                            state.copy(activeAlertId = null)
                        }
                    }
                    NotificationHelper.ACTION_TOGGLE_PAUSE_FROM_NOTIF -> {
                        val hasExpected = intent.hasExtra(NotificationHelper.EXTRA_EXPECTED_RUNNING)
                        val expectedRunning = intent.getBooleanExtra(
                            NotificationHelper.EXTRA_EXPECTED_RUNNING,
                            false
                        )
                        val scheduler = AlarmScheduler(appContext)
                        val updated = dataStore.updateState { state ->
                            when (state.status) {
                                TimerStatus.RUNNING -> {
                                    if (hasExpected && !expectedRunning) return@updateState state
                                    val elapsed = state.elapsedMs(nowMs).coerceIn(0L, TOTAL_MS)
                                    state.copy(
                                        status = TimerStatus.PAUSED,
                                        pausedElapsedMs = elapsed
                                    )
                                }
                                TimerStatus.PAUSED -> {
                                    if (hasExpected && expectedRunning) return@updateState state
                                    val newStart = nowMs - state.pausedElapsedMs
                                    state.copy(
                                        status = TimerStatus.RUNNING,
                                        startTimestamp = newStart
                                    )
                                }
                                TimerStatus.IDLE, TimerStatus.FINISHED -> state
                            }
                        }

                        when (updated.status) {
                            TimerStatus.RUNNING -> scheduler.scheduleAlarmsForState(updated, nowMs)
                            TimerStatus.PAUSED -> {
                                scheduler.cancelBakeAlarms()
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
