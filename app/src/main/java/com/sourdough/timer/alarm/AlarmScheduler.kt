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
import java.util.Calendar
import java.util.TimeZone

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
        val allowBakingOvertimeOnly = state.bakeStage == BakeStage.BAKING &&
            state.status == TimerStatus.FINISHED &&
            BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in state.checkedIds
        if (state.status != TimerStatus.RUNNING && !allowBakingOvertimeOnly) return

        val timings = ScalingCalculator.timings(state.flourGrams, state.loafCount)
        when (state.bakeStage) {
            BakeStage.BULK_FERMENTATION -> {
                val steps = ScalingCalculator.scaledBulkSteps(state.flourGrams, state.loafCount)
                for (step in steps) {
                    if (step.id in state.checkedIds || step.id in state.triggeredIds) continue
                    val triggerAtMs = startTs + step.offsetMs
                    if (triggerAtMs <= nowMs) continue
                    val pendingIntent = createStepPendingIntent(context, step.id, triggerAtMs)
                    scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                }
            }
            BakeStage.FIRST_SHAPING -> {
                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (targetId !in state.checkedIds && targetId !in state.triggeredIds) {
                    val triggerAtMs = startTs + timings.firstShapingDurationMs
                    if (triggerAtMs > nowMs) {
                        val pendingIntent = createStepPendingIntent(context, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.BAKING -> {
                if (state.status == TimerStatus.RUNNING) {
                    for (phase in com.sourdough.timer.data.OvenPhase.entries) {
                        val targetId = BakeAlarmTarget.phaseTargetId(phase)
                        if (targetId in state.checkedIds || targetId in state.triggeredIds) continue
                        val triggerAtMs = startTs + timings.ovenPhaseEndOffsetMs(phase)
                        if (triggerAtMs <= nowMs) continue
                        val pendingIntent = createStepPendingIntent(context, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
                val overtimeId = BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
                if (BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in state.checkedIds &&
                    overtimeId !in state.checkedIds &&
                    overtimeId !in state.triggeredIds
                ) {
                    val overtimeTriggerAtMs =
                        startTs + timings.totalBakingDurationMs + BakeAlarmTarget.OVEN_OVERTIME_DELAY_MS
                    if (overtimeTriggerAtMs > nowMs) {
                        val pendingIntent =
                            createStepPendingIntent(context, overtimeId, overtimeTriggerAtMs)
                        scheduleWakeupAlarm(overtimeTriggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.COOLING -> {
                val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                if (targetId !in state.checkedIds && targetId !in state.triggeredIds) {
                    val triggerAtMs = startTs + timings.coolingDurationMs
                    if (triggerAtMs > nowMs) {
                        val pendingIntent = createStepPendingIntent(context, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.PREPARATION, BakeStage.SECOND_SHAPING, BakeStage.COLD_PROOF, BakeStage.COMPLETED -> Unit
        }
    }

    fun scheduleFeedReminder(state: SourdoughState, nowMs: Long = System.currentTimeMillis()) {
        if (!state.feedReminderEnabled) {
            cancelFeedReminder()
            return
        }
        val triggerAtMs = computeNextFeedReminderAtMs(
            nowMs = nowMs,
            hour = state.feedReminderHour,
            minute = state.feedReminderMinute
        )
        val pendingIntent = createFeedReminderPendingIntent(context)
        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
    }

    fun cancelBakeAlarms() {
        cancelBakeAlarms(context)
    }

    fun cancelOvenOvertimeAlarm() {
        cancelOvenOvertimeAlarm(context)
    }

    fun cancelFeedReminder() {
        cancelFeedReminder(context)
    }

    private fun scheduleWakeupAlarm(triggerAtMs: Long, pendingIntent: PendingIntent) {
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

    companion object {
        const val FEED_REMINDER_REQUEST_CODE = 9100
        const val ACTION_FEED_REMINDER_TRIGGER = "com.sourdough.timer.ACTION_FEED_REMINDER_TRIGGER"

        fun computeNextFeedReminderAtMs(
            nowMs: Long,
            hour: Int,
            minute: Int,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val safeHour = hour.coerceIn(0, 23)
            val safeMinute = minute.coerceIn(0, 59)
            val calendar = Calendar.getInstance(timeZone).apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, safeHour)
                set(Calendar.MINUTE, safeMinute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (calendar.timeInMillis <= nowMs + 1000L) {
                calendar.add(Calendar.DAY_OF_YEAR, 1)
            }
            return calendar.timeInMillis
        }

        fun cancelBakeAlarms(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            for (targetId in BakeAlarmTarget.ALL_ALARM_TARGET_IDS) {
                val pendingIntent = createStepPendingIntent(context, targetId, 0L)
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }

        fun cancelOvenOvertimeAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = createStepPendingIntent(
                context,
                BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME,
                0L
            )
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        fun cancelFeedReminder(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = createFeedReminderPendingIntent(context)
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }

        private fun createStepPendingIntent(
            context: Context,
            targetId: Int,
            scheduledAtMs: Long
        ): PendingIntent {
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

        private fun createFeedReminderPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, FeedReminderReceiver::class.java).apply {
                action = ACTION_FEED_REMINDER_TRIGGER
            }
            return PendingIntent.getBroadcast(
                context,
                FEED_REMINDER_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
