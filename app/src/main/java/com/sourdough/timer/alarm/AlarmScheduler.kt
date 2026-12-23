package com.sourdough.timer.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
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
        scheduleAlarmsForBake(state.activeBake, nowMs)
    }

    fun rescheduleAllBakes(state: SourdoughState, nowMs: Long = System.currentTimeMillis()) {
        for (bake in state.safeBakes) {
            scheduleAlarmsForBake(bake, nowMs)
        }
    }

    fun scheduleAlarmsForBake(bake: BakeSession, nowMs: Long = System.currentTimeMillis()) {
        cancelBakeAlarms(bake.slot)

        val startTs = bake.startTimestamp ?: return
        val allowBakingOvertimeOnly = bake.bakeStage == BakeStage.BAKING &&
            bake.status == TimerStatus.FINISHED &&
            BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds
        if (bake.status != TimerStatus.RUNNING && !allowBakingOvertimeOnly) return

        val timings = ScalingCalculator.timings(bake.flourGrams, bake.loafCount)
        when (bake.bakeStage) {
            BakeStage.PREPARATION -> {
                val targetId = BakeAlarmTarget.TARGET_ID_AUTOLYSE
                if (targetId !in bake.checkedIds && targetId !in bake.triggeredIds) {
                    val triggerAtMs = startTs + BakeAlarmTarget.AUTOLYSE_DURATION_MS
                    if (triggerAtMs > nowMs) {
                        val pendingIntent = createStepPendingIntent(context, bake.id, bake.slot, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.BULK_FERMENTATION -> {
                val steps = ScalingCalculator.scaledBulkSteps(bake.flourGrams, bake.loafCount)
                for (step in steps) {
                    if (step.id in bake.checkedIds || step.id in bake.triggeredIds) continue
                    val triggerAtMs = startTs + step.offsetMs
                    if (triggerAtMs <= nowMs) continue
                    val pendingIntent = createStepPendingIntent(context, bake.id, bake.slot, step.id, triggerAtMs)
                    scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                }
            }
            BakeStage.FIRST_SHAPING -> {
                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (targetId !in bake.checkedIds && targetId !in bake.triggeredIds) {
                    val triggerAtMs = startTs + timings.firstShapingDurationMs
                    if (triggerAtMs > nowMs) {
                        val pendingIntent = createStepPendingIntent(context, bake.id, bake.slot, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.BAKING -> {
                if (bake.status == TimerStatus.RUNNING) {
                    for (phase in OvenPhase.entries) {
                        val targetId = BakeAlarmTarget.phaseTargetId(phase)
                        if (targetId in bake.checkedIds || targetId in bake.triggeredIds) continue
                        val triggerAtMs = startTs + timings.ovenPhaseEndOffsetMs(phase)
                        if (triggerAtMs <= nowMs) continue
                        val pendingIntent = createStepPendingIntent(context, bake.id, bake.slot, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
                val overtimeId = BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
                if (BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds &&
                    overtimeId !in bake.checkedIds &&
                    overtimeId !in bake.triggeredIds
                ) {
                    val overtimeTriggerAtMs =
                        startTs + timings.totalBakingDurationMs + BakeAlarmTarget.OVEN_OVERTIME_DELAY_MS
                    if (overtimeTriggerAtMs > nowMs) {
                        val pendingIntent =
                            createStepPendingIntent(context, bake.id, bake.slot, overtimeId, overtimeTriggerAtMs)
                        scheduleWakeupAlarm(overtimeTriggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.COMPLETED -> {
                val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                if (targetId !in bake.checkedIds && targetId !in bake.triggeredIds) {
                    val triggerAtMs = startTs + timings.coolingDurationMs
                    if (triggerAtMs > nowMs) {
                        val pendingIntent = createStepPendingIntent(context, bake.id, bake.slot, targetId, triggerAtMs)
                        scheduleWakeupAlarm(triggerAtMs, pendingIntent)
                    }
                }
            }
            BakeStage.SECOND_SHAPING, BakeStage.COLD_PROOF -> Unit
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

    fun cancelBakeAlarms(slot: Int = 0) {
        cancelBakeAlarms(context, slot)
    }

    fun cancelOvenOvertimeAlarm(slot: Int = 0) {
        cancelOvenOvertimeAlarm(context, slot)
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

        fun cancelBakeAlarms(context: Context, slot: Int = 0) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            for (targetId in BakeAlarmTarget.ALL_ALARM_TARGET_IDS) {
                val pendingIntent = createStepPendingIntent(context, "", slot, targetId, 0L)
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }

        fun cancelOvenOvertimeAlarm(context: Context, slot: Int = 0) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pendingIntent = createStepPendingIntent(
                context,
                "",
                slot,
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
            bakeId: String,
            slot: Int,
            targetId: Int,
            scheduledAtMs: Long
        ): PendingIntent {
            val intent = Intent(context, FermentationAlarmReceiver::class.java).apply {
                action = NotificationHelper.ACTION_ALARM_TRIGGER
                putExtra(NotificationHelper.EXTRA_STEP_ID, targetId)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_AT, scheduledAtMs)
                if (bakeId.isNotBlank()) {
                    putExtra(NotificationHelper.EXTRA_BAKE_ID, bakeId)
                }
            }
            return PendingIntent.getBroadcast(
                context,
                BakeSession.requestCodeFor(slot, targetId),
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
