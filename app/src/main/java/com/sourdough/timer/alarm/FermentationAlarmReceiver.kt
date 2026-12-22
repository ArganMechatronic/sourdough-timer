package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.findStepById
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FermentationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val stepId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        val step = findStepById(stepId) ?: return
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
                if (current.status != TimerStatus.RUNNING ||
                    stepId in current.checkedIds ||
                    stepId in current.triggeredIds
                ) {
                    return@launch
                }

                val updated = dataStore.updateState { state ->
                    val newTriggered = state.triggeredIds + stepId
                    if (stepId == 8) {
                        state.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = TOTAL_MS,
                            triggeredIds = newTriggered,
                            activeAlertId = stepId
                        )
                    } else {
                        state.copy(
                            triggeredIds = newTriggered,
                            activeAlertId = stepId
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
                        stepId = stepId,
                        scheduledAtMs = scheduledAtMs,
                        muted = updated.muted,
                        lang = updated.lang
                    )
                } catch (_: Exception) {
                    NotificationHelper.showFallbackNotification(
                        context = appContext,
                        step = step,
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
