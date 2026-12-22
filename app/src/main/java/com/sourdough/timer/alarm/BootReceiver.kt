package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimerStatus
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
                    val elapsedMs = current.elapsedMs(nowMs)
                    val passedStepIds = FERMENTATION_STEPS
                        .filter { elapsedMs >= it.offsetMs }
                        .map { it.id }
                        .toSet()

                    val updated = dataStore.updateState { state ->
                        val mergedTriggered = state.triggeredIds + passedStepIds
                        if (elapsedMs >= TOTAL_MS) {
                            state.copy(
                                status = TimerStatus.FINISHED,
                                pausedElapsedMs = TOTAL_MS,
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
