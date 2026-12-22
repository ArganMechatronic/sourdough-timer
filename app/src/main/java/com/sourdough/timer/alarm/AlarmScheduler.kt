package com.sourdough.timer.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.ScalingCalculator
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
        cancelBakeAlarms()

        val startTs = state.startTimestamp ?: return
        if (state.status != TimerStatus.RUNNING) return

        val timings = ScalingCalculator.timings(state.flourGrams, state.loafCount)
        when (state.bakeStage) {
            BakeStage.BULK_FERMENTATION -> {
                val steps = ScalingCalculator.scaledBulkSteps(state.flourGrams, state.loafCount)
                for (step in steps) {
                    if (step.id in state.checkedIds || step.id in state.triggeredIds) continue
                    val triggerAtMs = startTs + step.offsetMs
                    if (triggerAtMs <= nowMs) continue
                    scheduleTargetAlarm(step.id, triggerAtMs)
                }
            }
            BakeStage.FIRST_SHAPING -> {
                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (targetId !in state.checkedIds && targetId !in state.triggeredIds) {
                    val triggerAtMs = startTs + timings.firstShapingDurationMs
                    if (triggerAtMs > nowMs) {
                        scheduleTargetAlarm(targetId, triggerAtMs)
                    }
                }
            }
            BakeStage.BAKING -> {
                val target = state.currentOvenTarget()
                if (target.id !in state.checkedIds && target.id !in state.triggeredIds) {
                    val triggerAtMs = startTs + timings.ovenDurationMs(state.ovenPhase)
                    if (triggerAtMs > nowMs) {
                        scheduleTargetAlarm(target.id, triggerAtMs)
                    }
                }
            }
            BakeStage.SECOND_SHAPING, BakeStage.COLD_PROOF, BakeStage.COMPLETED -> Unit
        }
    }

    private fun scheduleTargetAlarm(targetId: Int, triggerAtMs: Long) {
        val pendingIntent = createStepPendingIntent(targetId, triggerAtMs)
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

    fun cancelBakeAlarms() {
        for (targetId in BakeAlarmTarget.ALL_ALARM_TARGET_IDS) {
            val pendingIntent = createStepPendingIntent(targetId, 0L)
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    fun cancelAllAlarms() {
        cancelBakeAlarms()
    }

    private fun createStepPendingIntent(targetId: Int, scheduledAtMs: Long): PendingIntent {
        val intent = Intent(context, FermentationAlarmReceiver::class.java).apply {
            action = NotificationHelper.ACTION_ALARM_TRIGGER
            putExtra(NotificationHelper.EXTRA_STEP_ID, targetId)
            putExtra(NotificationHelper.EXTRA_SCHEDULED_AT, scheduledAtMs)
        }
        return PendingIntent.getBroadcast(
            context,
            BakeAlarmTarget.REQUEST_CODE_BASE + targetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
