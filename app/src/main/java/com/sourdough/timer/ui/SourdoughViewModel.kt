package com.sourdough.timer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SourdoughViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SourdoughApp
    private val dataStore = app.dataStore
    private val alarmScheduler = app.alarmScheduler

    val state: StateFlow<SourdoughState> = dataStore.stateFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SourdoughState()
    )

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _canPostNotifications = MutableStateFlow(NotificationHelper.canPostNotifications(application))
    val canPostNotifications: StateFlow<Boolean> = _canPostNotifications.asStateFlow()

    init {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMs.value = now
                checkForegroundTriggers(now)
                delay(500L)
            }
        }
    }

    fun refreshPermissionStatus() {
        _canPostNotifications.value = NotificationHelper.canPostNotifications(app)
        // If exact alarm permission was just granted while running, reschedule exact alarms.
        val current = state.value
        if (current.status == TimerStatus.RUNNING) {
            alarmScheduler.scheduleAlarmsForState(current)
        }
        if (current.feedReminderEnabled) {
            alarmScheduler.scheduleFeedReminder(current)
        }
        syncOngoingBakeNotification(current)
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshPermissionStatus()
        val tr = Strings.forLang(state.value.lang)
        emitToast(if (granted) tr.toastNotifEnabled else tr.toastNotifDenied)
    }

    private suspend fun checkForegroundTriggers(now: Long) {
        val current = state.value
        val startTs = current.startTimestamp ?: return

        // Safety overtime alarm check after oven baking completes while bread is still unconfirmed
        if (current.bakeStage == BakeStage.BAKING && current.status == TimerStatus.FINISHED) {
            val timings = current.currentTimings()
            val overtimeId = BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
            val overtimeTriggerAt = startTs + timings.totalBakingDurationMs + BakeAlarmTarget.OVEN_OVERTIME_DELAY_MS
            if (now >= overtimeTriggerAt &&
                BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in current.checkedIds &&
                overtimeId !in current.checkedIds &&
                overtimeId !in current.triggeredIds
            ) {
                val updated = dataStore.updateState { s ->
                    if (s.bakeStage != BakeStage.BAKING ||
                        BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN in s.checkedIds ||
                        overtimeId in s.triggeredIds
                    ) {
                        return@updateState s
                    }
                    s.copy(
                        triggeredIds = s.triggeredIds + overtimeId,
                        activeAlertId = overtimeId
                    )
                }
                val target = resolveAlarmTarget(overtimeId, updated) ?: return
                fireAlarmForTarget(target, overtimeTriggerAt, updated)
                syncOngoingBakeNotification(updated, now)
            }
            return
        }

        if (current.status != TimerStatus.RUNNING) return

        when (current.bakeStage) {
            BakeStage.BULK_FERMENTATION -> {
                val steps = ScalingCalculator.scaledBulkSteps(current.flourGrams, current.loafCount)
                val stageDurationMs = ScalingCalculator.scaledBulkDurationMs(
                    current.flourGrams,
                    current.loafCount
                )
                val elapsed = current.currentStageElapsedMs(now)
                val newlyDue = steps.filter { step ->
                    elapsed >= step.offsetMs && step.id !in current.triggeredIds
                }

                if (newlyDue.isEmpty() && elapsed < stageDurationMs) return

                val latestDue = newlyDue.lastOrNull()
                val updated = dataStore.updateState { s ->
                    if (s.status != TimerStatus.RUNNING || s.bakeStage != BakeStage.BULK_FERMENTATION) {
                        return@updateState s
                    }
                    val newTriggered = s.triggeredIds + newlyDue.map { it.id }
                    val nextAlertId = if (latestDue != null && latestDue.id !in s.checkedIds) {
                        latestDue.id
                    } else {
                        s.activeAlertId
                    }
                    if (elapsed >= stageDurationMs) {
                        s.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = newTriggered,
                            activeAlertId = nextAlertId
                        )
                    } else {
                        s.copy(
                            triggeredIds = newTriggered,
                            activeAlertId = nextAlertId
                        )
                    }
                }

                if (latestDue != null && latestDue.id !in current.checkedIds) {
                    val target = BakeAlarmTarget.BulkStepTarget(latestDue)
                    val scheduledAt = (updated.startTimestamp ?: now) + latestDue.offsetMs
                    fireAlarmForTarget(target, scheduledAt, updated)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.FIRST_SHAPING -> {
                val stageDurationMs = activeStageDurationMs(current)
                val elapsed = current.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (targetId in current.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    if (s.status != TimerStatus.RUNNING || s.bakeStage != BakeStage.FIRST_SHAPING) {
                        return@updateState s
                    }
                    val nextAlertId = if (targetId !in s.checkedIds) targetId else s.activeAlertId
                    s.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = s.triggeredIds + targetId,
                        activeAlertId = nextAlertId
                    )
                }

                if (targetId !in current.checkedIds) {
                    val target = resolveAlarmTarget(targetId, updated) ?: return
                    val scheduledAt = (updated.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.BAKING -> {
                val timings = current.currentTimings()
                val stageDurationMs = timings.totalBakingDurationMs
                val elapsed = current.currentStageElapsedMs(now)
                val newlyDuePhases = OvenPhase.entries.filter { phase ->
                    val targetId = BakeAlarmTarget.phaseTargetId(phase)
                    elapsed >= timings.ovenPhaseEndOffsetMs(phase) && targetId !in current.triggeredIds
                }

                if (newlyDuePhases.isEmpty() && elapsed < stageDurationMs) return

                val latestPhase = newlyDuePhases.lastOrNull()
                val latestTargetId = latestPhase?.let { BakeAlarmTarget.phaseTargetId(it) }
                val livePhase = timings.ovenPhaseAtElapsedMs(elapsed)

                val updated = dataStore.updateState { s ->
                    if (s.status != TimerStatus.RUNNING || s.bakeStage != BakeStage.BAKING) {
                        return@updateState s
                    }
                    val newTriggered = s.triggeredIds + newlyDuePhases.map { BakeAlarmTarget.phaseTargetId(it) }
                    val nextAlertId = if (latestTargetId != null && latestTargetId !in s.checkedIds) {
                        latestTargetId
                    } else {
                        s.activeAlertId
                    }
                    if (elapsed >= stageDurationMs) {
                        s.copy(
                            ovenPhase = OvenPhase.UPSIDE_DOWN,
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = newTriggered,
                            activeAlertId = nextAlertId
                        )
                    } else {
                        // Automatically advance ovenPhase while staying RUNNING
                        s.copy(
                            ovenPhase = livePhase,
                            triggeredIds = newTriggered,
                            activeAlertId = nextAlertId
                        )
                    }
                }

                if (latestPhase != null && latestTargetId != null && latestTargetId !in current.checkedIds) {
                    val target = resolveAlarmTarget(latestTargetId, updated) ?: return
                    val scheduledAt = (updated.startTimestamp ?: now) + timings.ovenPhaseEndOffsetMs(latestPhase)
                    fireAlarmForTarget(target, scheduledAt, updated)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.COOLING -> {
                val stageDurationMs = activeStageDurationMs(current)
                val elapsed = current.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                if (targetId in current.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    if (s.status != TimerStatus.RUNNING || s.bakeStage != BakeStage.COOLING) {
                        return@updateState s
                    }
                    val nextAlertId = if (targetId !in s.checkedIds) targetId else s.activeAlertId
                    s.copy(
                        status = TimerStatus.FINISHED,
                        pausedElapsedMs = stageDurationMs,
                        triggeredIds = s.triggeredIds + targetId,
                        activeAlertId = nextAlertId
                    )
                }

                if (targetId !in current.checkedIds) {
                    val target = resolveAlarmTarget(targetId, updated) ?: return
                    val scheduledAt = (updated.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.PREPARATION,
            BakeStage.SECOND_SHAPING,
            BakeStage.COLD_PROOF,
            BakeStage.COMPLETED -> Unit
        }
    }

    private fun fireAlarmForTarget(
        target: BakeAlarmTarget,
        scheduledAtMs: Long,
        state: SourdoughState
    ) {
        try {
            AlarmPlaybackService.start(
                context = app,
                stepId = target.id,
                scheduledAtMs = scheduledAtMs,
                muted = state.muted,
                lang = state.lang,
                flourGrams = state.flourGrams,
                loafCount = state.loafCount
            )
        } catch (_: Exception) {
            NotificationHelper.showFallbackNotification(
                context = app,
                target = target,
                scheduledAtMs = scheduledAtMs,
                lang = state.lang,
                muted = state.muted
            )
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            val updated = dataStore.updateState { it.copy(lang = lang) }
            NotificationHelper.ensureChannels(app, lang)
            syncOngoingBakeNotification(updated)
        }
    }

    fun setActiveTab(tab: AppTab) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(activeTab = tab) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(themeMode = mode) }
        }
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            dataStore.updateState { s -> s.copy(themeMode = s.themeMode.next()) }
        }
    }

    fun setScale(scale: Int) {
        val loaves = if (scale == 2) 2 else 1
        setFlourAndLoaves(500 * loaves, loaves)
    }

    fun setFlourGrams(grams: Int) {
        val current = state.value
        if (current.isScalingLocked()) return
        val clamped = ScalingCalculator.clampFlourGrams(grams)
        viewModelScope.launch {
            dataStore.updateState { s ->
                if (s.isScalingLocked()) return@updateState s
                s.copy(
                    flourGrams = clamped,
                    scale = if (s.loafCount >= 2) 2 else 1
                )
            }
        }
    }

    fun adjustFlourGrams(delta: Int) {
        setFlourGrams(state.value.flourGrams + delta)
    }

    fun setLoafCount(count: Int) {
        val current = state.value
        if (current.isScalingLocked()) return
        val clamped = ScalingCalculator.clampLoafCount(count)
        viewModelScope.launch {
            dataStore.updateState { s ->
                if (s.isScalingLocked()) return@updateState s
                s.copy(
                    loafCount = clamped,
                    scale = if (clamped >= 2) 2 else 1
                )
            }
        }
    }

    private fun setFlourAndLoaves(flourGrams: Int, loafCount: Int) {
        if (state.value.isScalingLocked()) return
        val clampedFlour = ScalingCalculator.clampFlourGrams(flourGrams)
        val clampedLoaves = ScalingCalculator.clampLoafCount(loafCount)
        viewModelScope.launch {
            dataStore.updateState { s ->
                if (s.isScalingLocked()) return@updateState s
                s.copy(
                    flourGrams = clampedFlour,
                    loafCount = clampedLoaves,
                    scale = if (clampedLoaves >= 2) 2 else 1
                )
            }
        }
    }

    fun toggleIngredient(ingredientId: String) {
        viewModelScope.launch {
            dataStore.updateState { s ->
                val updated = if (ingredientId in s.checkedIngredients) {
                    s.checkedIngredients - ingredientId
                } else {
                    s.checkedIngredients + ingredientId
                }
                s.copy(checkedIngredients = updated)
            }
        }
    }

    fun startOrPauseTimer(onRequestReset: () -> Unit) {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        val stageDurationMs = current.currentStageDurationMs()

        when (current.status) {
            TimerStatus.IDLE -> {
                viewModelScope.launch {
                    val updated = dataStore.updateState { s ->
                        s.copy(
                            status = TimerStatus.RUNNING,
                            startTimestamp = now,
                            pausedElapsedMs = 0L
                        )
                    }
                    alarmScheduler.scheduleAlarmsForState(updated, now)
                    syncOngoingBakeNotification(updated, now)
                    emitToast(
                        if (updated.bakeStage == BakeStage.BULK_FERMENTATION) {
                            tr.toastStarted
                        } else {
                            tr.toastStageStarted
                        }
                    )
                }
            }
            TimerStatus.PAUSED -> {
                viewModelScope.launch {
                    val updated = dataStore.updateState { s ->
                        val newStart = now - s.pausedElapsedMs
                        s.copy(
                            status = TimerStatus.RUNNING,
                            startTimestamp = newStart
                        )
                    }
                    alarmScheduler.scheduleAlarmsForState(updated, now)
                    syncOngoingBakeNotification(updated, now)
                    emitToast(tr.toastResumed)
                }
            }
            TimerStatus.RUNNING -> {
                viewModelScope.launch {
                    val elapsed = current.currentStageElapsedMs(now).coerceIn(0L, stageDurationMs)
                    val updated = dataStore.updateState { s ->
                        s.copy(
                            status = TimerStatus.PAUSED,
                            pausedElapsedMs = elapsed
                        )
                    }
                    alarmScheduler.cancelBakeAlarms()
                    AlarmPlaybackService.stop(app)
                    syncOngoingBakeNotification(updated, now)
                    emitToast(tr.toastPaused)
                }
            }
            TimerStatus.FINISHED -> {
                onRequestReset()
            }
        }
    }

    fun proceedToBulkFermentation() {
        val current = state.value
        if (current.bakeStage != BakeStage.PREPARATION) return
        val now = System.currentTimeMillis()

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.PREPARATION) return@updateState s
                s.copy(
                    bakeStage = BakeStage.BULK_FERMENTATION,
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }

    fun proceedToFirstShaping() {
        val current = state.value
        if (current.bakeStage != BakeStage.BULK_FERMENTATION) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.BULK_FERMENTATION) return@updateState s
                val stageElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + stageElapsed,
                    bakeStage = BakeStage.FIRST_SHAPING,
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }

    fun proceedToSecondShaping() {
        val current = state.value
        if (current.bakeStage != BakeStage.FIRST_SHAPING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.FIRST_SHAPING) return@updateState s
                val stageElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + stageElapsed,
                    bakeStage = BakeStage.SECOND_SHAPING,
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }

    fun putInFridgeStartChronometer() {
        val current = state.value
        if (current.bakeStage != BakeStage.SECOND_SHAPING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.SECOND_SHAPING) return@updateState s
                s.copy(
                    bakeStage = BakeStage.COLD_PROOF,
                    fridgeStartTimestamp = now,
                    status = TimerStatus.RUNNING,
                    startTimestamp = now,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }

    fun startBaking() {
        val current = state.value
        if (current.bakeStage != BakeStage.COLD_PROOF) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.COLD_PROOF) return@updateState s
                val fridgeElapsed = s.fridgeElapsedMs(now)
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + fridgeElapsed,
                    bakeStage = BakeStage.BAKING,
                    ovenPhase = OvenPhase.CLOSED,
                    fridgeStartTimestamp = null,
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }

    fun startNextOvenPhase() {
        val current = state.value
        if (current.bakeStage != BakeStage.BAKING) return
        current.ovenPhase.nextPhase() ?: return
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.BAKING) return@updateState s
                val targetNext = s.ovenPhase.nextPhase() ?: return@updateState s
                val phaseElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + phaseElapsed,
                    ovenPhase = targetNext,
                    status = TimerStatus.RUNNING,
                    startTimestamp = now,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            alarmScheduler.scheduleAlarmsForState(updated, now)
            syncOngoingBakeNotification(updated, now)
            emitToast(tr.toastStageStarted)
        }
    }

    fun proceedToCooling() {
        val current = state.value
        if (current.bakeStage != BakeStage.BAKING) return
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.BAKING) {
                    return@updateState s
                }
                val bakeElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                // Auto-start cooling timer immediately when bread comes out of the oven onto the grid
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + bakeElapsed,
                    bakeStage = BakeStage.COOLING,
                    status = TimerStatus.RUNNING,
                    startTimestamp = now,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            alarmScheduler.scheduleAlarmsForState(updated, now)
            syncOngoingBakeNotification(updated, now)
            emitToast(tr.toastStageStarted)
        }
    }

    fun finishBake() {
        val current = state.value
        if (current.bakeStage != BakeStage.BAKING && current.bakeStage != BakeStage.COOLING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.BAKING && s.bakeStage != BakeStage.COOLING) {
                    return@updateState s
                }
                val stageElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + stageElapsed,
                    bakeStage = BakeStage.COMPLETED,
                    status = TimerStatus.FINISHED,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated, now)
        }
    }
    fun toggleStepChecked(stepId: Int) {
        viewModelScope.launch {
            val current = state.value
            val isCurrentlyChecked = stepId in current.checkedIds
            val updated = dataStore.updateState { s ->
                if (!isCurrentlyChecked) {
                    val clearAlert = s.activeAlertId == stepId
                    s.copy(
                        checkedIds = s.checkedIds + stepId,
                        activeAlertId = if (clearAlert) null else s.activeAlertId
                    )
                } else {
                    s.copy(checkedIds = s.checkedIds - stepId)
                }
            }
            if (!isCurrentlyChecked && current.activeAlertId == stepId) {
                AlarmPlaybackService.stop(app)
            }
            if (updated.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForState(updated)
            }
            syncOngoingBakeNotification(updated)
        }
    }

    fun acknowledgeActiveAlert() {
        val current = state.value
        val alertId = current.activeAlertId ?: return
        val tr = Strings.forLang(current.lang)

        AlarmPlaybackService.stop(app)
        if (alertId == BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN ||
            alertId == BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
        ) {
            alarmScheduler.cancelOvenOvertimeAlarm()
        }
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(
                    checkedIds = s.checkedIds + alertId,
                    activeAlertId = null
                )
            }
            syncOngoingBakeNotification(updated)
            emitToast(tr.toastStepAck)
        }
    }

    fun silenceActiveAlert() {
        val tr = Strings.forLang(state.value.lang)
        AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.copy(activeAlertId = null)
            }
            emitToast(tr.toastSilenced)
        }
    }

    fun toggleMute() {
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(muted = !s.muted)
            }
            if (updated.muted) {
                AlarmPlaybackService.stop(app)
            }
        }
    }

    fun unmuteSound() {
        viewModelScope.launch {
            dataStore.updateState { s -> s.copy(muted = false) }
        }
    }

    fun updateFeedReminder(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(
                    feedReminderEnabled = enabled,
                    feedReminderHour = safeHour,
                    feedReminderMinute = safeMinute
                )
            }
            if (updated.feedReminderEnabled) {
                alarmScheduler.scheduleFeedReminder(updated)
                val formatted = "%02d:%02d".format(java.util.Locale.US, safeHour, safeMinute)
                emitToast(Strings.forLang(updated.lang).toastFeedReminderSaved(formatted))
            } else {
                alarmScheduler.cancelFeedReminder()
                emitToast(Strings.forLang(updated.lang).toastFeedReminderDisabled)
            }
        }
    }
    fun performReset() {
        val tr = Strings.forLang(state.value.lang)
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            val updated = dataStore.updateState { s -> s.afterReset() }
            syncOngoingBakeNotification(updated)
            emitToast(tr.toastReset)
        }
    }

    private fun syncOngoingBakeNotification(
        state: SourdoughState,
        nowMs: Long = System.currentTimeMillis()
    ) {
        NotificationHelper.updateOngoingBakeNotification(
            app,
            buildOngoingBakeSummary(state, nowMs)
        )
    }

    fun notifyAlreadyZero() {
        val tr = Strings.forLang(state.value.lang)
        emitToast(tr.toastAlreadyZero)
    }

    private fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }
}
