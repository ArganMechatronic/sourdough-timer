package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.isTargetValidForBake
import com.sourdough.timer.data.resolveAlarmTarget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FermentationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val targetId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        if (targetId <= 0) return
        val bakeIdExtra = intent.getStringExtra(NotificationHelper.EXTRA_BAKE_ID)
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
                val nowMs = System.currentTimeMillis()
                val dataStore = SourdoughDataStore(context.applicationContext)
                val current = dataStore.getCurrentState()
                val targetBake = current.findBake(bakeIdExtra) ?: return@launch
                val target = resolveAlarmTarget(targetId, targetBake, nowMs) ?: return@launch

                val statusAllowed = if (target is BakeAlarmTarget.OvenOvertimeTarget) {
                    (targetBake.status == TimerStatus.RUNNING || targetBake.status == TimerStatus.FINISHED) &&
                        BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in targetBake.checkedIds
                } else {
                    targetBake.status == TimerStatus.RUNNING
                }

                if (!statusAllowed ||
                    !isTargetValidForBake(target, targetBake) ||
                    targetId in targetBake.checkedIds ||
                    targetId in targetBake.triggeredIds
                ) {
                    return@launch
                }

                val stageDurationMs = activeStageDurationMs(targetBake, nowMs)
                val updated = dataStore.updateState { state ->
                    state.updateBake(targetBake.id) { bake ->
                        val stillAllowed = if (target is BakeAlarmTarget.OvenOvertimeTarget) {
                            (bake.status == TimerStatus.RUNNING || bake.status == TimerStatus.FINISHED) &&
                                BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds
                        } else {
                            bake.status == TimerStatus.RUNNING
                        }
                        if (!stillAllowed || !isTargetValidForBake(target, bake)) {
                            return@updateBake bake
                        }
                        val newTriggered = bake.triggeredIds + targetId
                        when (target) {
                            is BakeAlarmTarget.OvenPhaseTarget -> {
                                val nextPhase = target.phase.nextPhase()
                                if (nextPhase != null) {
                                    bake.copy(
                                        ovenPhase = nextPhase,
                                        triggeredIds = newTriggered,
                                        activeAlertId = targetId
                                    )
                                } else {
                                    bake.copy(
                                        ovenPhase = target.phase,
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = stageDurationMs,
                                        triggeredIds = newTriggered,
                                        activeAlertId = targetId
                                    )
                                }
                            }
                            is BakeAlarmTarget.OvenOvertimeTarget -> {
                                bake.copy(
                                    status = TimerStatus.FINISHED,
                                    pausedElapsedMs = stageDurationMs,
                                    triggeredIds = newTriggered,
                                    activeAlertId = targetId
                                )
                            }
                            else -> {
                                if (target.stopsTimerOnTrigger) {
                                    bake.copy(
                                        status = TimerStatus.FINISHED,
                                        pausedElapsedMs = stageDurationMs,
                                        triggeredIds = newTriggered,
                                        activeAlertId = targetId
                                    )
                                } else {
                                    bake.copy(
                                        triggeredIds = newTriggered,
                                        activeAlertId = targetId
                                    )
                                }
                            }
                        }
                    }
                }

                val updatedBake = updated.findBake(targetBake.id) ?: targetBake
                val bakeNameForAlert = if (updated.safeBakes.size > 1) {
                    updatedBake.displayName(updated.lang)
                } else {
                    null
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
                        flourGrams = updatedBake.flourGrams,
                        loafCount = updatedBake.loafCount,
                        bakeId = updatedBake.id,
                        bakeName = bakeNameForAlert,
                        ringtoneUri = updated.alarmRingtoneUri
                    )
                } catch (_: Exception) {
                    NotificationHelper.showFallbackNotification(
                        context = appContext,
                        target = target,
                        scheduledAtMs = scheduledAtMs,
                        lang = updated.lang,
                        muted = updated.muted,
                        bakeId = updatedBake.id,
                        bakeName = bakeNameForAlert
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
