package com.sourdough.timer.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleAlarmsForState(state: SourdoughState, nowMs: Long = System.currentTimeMillis()) {
        cancelAllAlarms()

        val startTs = state.startTimestamp ?: return
        if (state.status != TimerStatus.RUNNING) return

        for (step in FERMENTATION_STEPS) {
            if (step.id in state.checkedIds || step.id in state.triggeredIds) continue

            val triggerAtMs = startTs + step.offsetMs
            if (triggerAtMs <= nowMs) continue

            val pendingIntent = createStepPendingIntent(step.id, triggerAtMs)
            try {
                if (canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMs,
                        pendingIntent
                    )
                }
            } catch (_: SecurityException) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
            }
        }
    }

    fun cancelAllAlarms() {
        for (step in FERMENTATION_STEPS) {
            val pendingIntent = createStepPendingIntent(step.id, 0L)
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun createStepPendingIntent(stepId: Int, scheduledAtMs: Long): PendingIntent {
        val intent = Intent(context, FermentationAlarmReceiver::class.java).apply {
            action = NotificationHelper.ACTION_ALARM_TRIGGER
            putExtra(NotificationHelper.EXTRA_STEP_ID, stepId)
            putExtra(NotificationHelper.EXTRA_SCHEDULED_AT, scheduledAtMs)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_BASE + stepId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        private const val REQUEST_CODE_BASE = 9000
    }
}
