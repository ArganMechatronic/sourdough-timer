package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.isTargetValidForState
import com.sourdough.timer.data.resolveAlarmTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FermentationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val targetId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        if (targetId <= 0) return
        val scheduledAtMs = intent.getLongExtra(
            NotificationHelper.EXTRA_SCHEDULED_AT,
            System.currentTimeMillis()
        )

        val pendingResult = goAsync()
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SourdoughTimer:AlarmReceiverWakeLock"
        )
        wakeLock.acquire(10_000L)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = SourdoughDataStore(context.applicationContext)
                val current = dataStore.getCurrentState()
                val target = resolveAlarmTarget(targetId, current) ?: return@launch
                if (current.status != TimerStatus.RUNNING ||
                    !isTargetValidForState(target, current) ||
                    targetId in current.checkedIds ||
                    targetId in current.triggeredIds
                ) {
                    return@launch
                }

                val stageDurationMs = activeStageDurationMs(current)
                val updated = dataStore.updateState { state ->
                    if (state.status != TimerStatus.RUNNING || !isTargetValidForState(target, state)) {
                        return@updateState state
                    }
                    val newTriggered = state.triggeredIds + targetId
                    if (target.stopsTimerOnTrigger) {
                        state.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = newTriggered,
                            activeAlertId = targetId
                        )
                    } else {
                        state.copy(
                            triggeredIds = newTriggered,
                            activeAlertId = targetId
                        )
                    }
                }

                val appContext = context.applicationContext
                NotificationHelper.updateOngoingBakeNotification(
                    appContext,
                    buildOngoingBakeSummary(updated, System.currentTimeMillis())
                )

                try {
                    AlarmPlaybackService.start(
                        context = appContext,
                        stepId = targetId,
                        scheduledAtMs = scheduledAtMs,
                        muted = updated.muted,
                        lang = updated.lang,
                        flourGrams = updated.flourGrams,
                        loafCount = updated.loafCount
                    )
                } catch (_: Exception) {
                    NotificationHelper.showFallbackNotification(
                        context = appContext,
                        target = target,
                        scheduledAtMs = scheduledAtMs,
                        lang = updated.lang,
                        muted = updated.muted
                    )
                }
            } finally {
                if (wakeLock.isHeld) {
                    wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }
}
