package com.sourdough.timer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.AlarmTonePlayer
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughState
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
import java.util.Calendar
import java.util.Locale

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

    private val _canScheduleExactAlarms = MutableStateFlow(alarmScheduler.canScheduleExactAlarms())
    val canScheduleExactAlarms: StateFlow<Boolean> = _canScheduleExactAlarms.asStateFlow()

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
        _canScheduleExactAlarms.value = alarmScheduler.canScheduleExactAlarms()
        // If exact alarm permission was just granted while running, reschedule exact alarms.
        val current = state.value
        if (current.status == TimerStatus.RUNNING) {
            alarmScheduler.scheduleAlarmsForState(current)
        }
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshPermissionStatus()
        val tr = Strings.forLang(state.value.lang)
        emitToast(if (granted) tr.toastNotifEnabled else tr.toastNotifDenied)
    }

    private suspend fun checkForegroundTriggers(now: Long) {
        val current = state.value
        if (current.status != TimerStatus.RUNNING || current.startTimestamp == null) return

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
            }

            BakeStage.FIRST_SHAPING, BakeStage.BAKING -> {
                val stageDurationMs = activeStageDurationMs(current)
                val elapsed = current.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = if (current.bakeStage == BakeStage.FIRST_SHAPING) {
                    BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                } else {
                    BakeAlarmTarget.phaseTargetId(current.ovenPhase)
                }
                if (targetId in current.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    if (s.status != TimerStatus.RUNNING || s.bakeStage != current.bakeStage) {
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
            }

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
            dataStore.updateState { it.copy(lang = lang) }
            NotificationHelper.ensureChannels(app, lang)
        }
    }

    fun setActiveTab(tab: AppTab) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(activeTab = tab) }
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
                    emitToast(tr.toastResumed)
                }
            }
            TimerStatus.RUNNING -> {
                viewModelScope.launch {
                    val elapsed = current.currentStageElapsedMs(now).coerceIn(0L, stageDurationMs)
                    dataStore.updateState { s ->
                        s.copy(
                            status = TimerStatus.PAUSED,
                            pausedElapsedMs = elapsed
                        )
                    }
                    alarmScheduler.cancelBakeAlarms()
                    AlarmPlaybackService.stop(app)
                    emitToast(tr.toastPaused)
                }
            }
            TimerStatus.FINISHED -> {
                onRequestReset()
            }
        }
    }

    fun proceedToFirstShaping() {
        val current = state.value
        if (current.bakeStage != BakeStage.BULK_FERMENTATION) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            dataStore.updateState { s ->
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
        }
    }

    fun proceedToSecondShaping() {
        val current = state.value
        if (current.bakeStage != BakeStage.FIRST_SHAPING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            dataStore.updateState { s ->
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
        }
    }

    fun putInFridgeStartChronometer() {
        val current = state.value
        if (current.bakeStage != BakeStage.SECOND_SHAPING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            dataStore.updateState { s ->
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
        }
    }

    fun startBaking() {
        val current = state.value
        if (current.bakeStage != BakeStage.COLD_PROOF) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            dataStore.updateState { s ->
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
        }
    }

    fun startNextOvenPhase() {
        val current = state.value
        if (current.bakeStage != BakeStage.BAKING) return
        val nextPhase = current.ovenPhase.nextPhase() ?: return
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
            emitToast(tr.toastStageStarted)
        }
    }

    fun finishBake() {
        val current = state.value
        if (current.bakeStage != BakeStage.BAKING || current.ovenPhase != OvenPhase.UPSIDE_DOWN) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            dataStore.updateState { s ->
                if (s.bakeStage != BakeStage.BAKING || s.ovenPhase != OvenPhase.UPSIDE_DOWN) {
                    return@updateState s
                }
                val phaseElapsed = s.currentStageElapsedMs(now).coerceIn(0L, s.currentStageDurationMs())
                s.copy(
                    accumulatedPrepMs = s.accumulatedPrepMs + phaseElapsed,
                    bakeStage = BakeStage.COMPLETED,
                    status = TimerStatus.FINISHED,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    activeAlertId = null
                )
            }
        }
    }

    fun shiftStartEarlier(minutes: Int) {
        val current = state.value
        if (current.status == TimerStatus.FINISHED) return
        if (current.bakeStage !in setOf(
                BakeStage.BULK_FERMENTATION,
                BakeStage.FIRST_SHAPING,
                BakeStage.BAKING
            )
        ) {
            return
        }

        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        val shiftMs = minutes * 60_000L
        val stageDurationMs = current.currentStageDurationMs()

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                val nextStatus: TimerStatus
                val nextStart: Long
                val nextPausedElapsed: Long

                when (s.status) {
                    TimerStatus.IDLE -> {
                        nextStart = now - shiftMs
                        nextPausedElapsed = shiftMs.coerceAtMost(stageDurationMs)
                        nextStatus = if (shiftMs >= stageDurationMs) TimerStatus.FINISHED else TimerStatus.RUNNING
                    }
                    TimerStatus.RUNNING -> {
                        val shiftedStart = (s.startTimestamp ?: now) - shiftMs
                        val elapsed = (now - shiftedStart).coerceAtLeast(0L)
                        nextStart = shiftedStart
                        nextPausedElapsed = elapsed.coerceAtMost(stageDurationMs)
                        nextStatus = if (elapsed >= stageDurationMs) TimerStatus.FINISHED else TimerStatus.RUNNING
                    }
                    TimerStatus.PAUSED -> {
                        val newElapsed = (s.pausedElapsedMs + shiftMs).coerceAtMost(stageDurationMs)
                        nextStart = now - newElapsed
                        nextPausedElapsed = newElapsed
                        nextStatus = if (newElapsed >= stageDurationMs) TimerStatus.FINISHED else TimerStatus.PAUSED
                    }
                    TimerStatus.FINISHED -> return@updateState s
                }

                val effectiveElapsed = if (nextStatus == TimerStatus.RUNNING) {
                    (now - nextStart).coerceAtLeast(0L)
                } else {
                    nextPausedElapsed
                }

                val passedIds = if (s.bakeStage == BakeStage.BULK_FERMENTATION) {
                    ScalingCalculator.scaledBulkSteps(s.flourGrams, s.loafCount)
                        .filter { effectiveElapsed >= it.offsetMs }
                        .map { it.id }
                        .toSet()
                } else {
                    emptySet()
                }

                s.copy(
                    status = nextStatus,
                    startTimestamp = nextStart,
                    pausedElapsedMs = nextPausedElapsed,
                    triggeredIds = s.triggeredIds + passedIds
                )
            }

            if (updated.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForState(updated, now)
            } else {
                alarmScheduler.cancelBakeAlarms()
            }
            emitToast(tr.toastShifted(minutes))
        }
    }

    fun applyCustomStartTime(hour: Int, minute: Int) {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        val stageDurationMs = current.currentStageDurationMs()

        val calendar = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val candidateMs = calendar.timeInMillis
        if (candidateMs > now + 60_000L) {
            emitToast(tr.toastFutureTime)
            return
        }

        val elapsedMs = (now - candidateMs).coerceAtLeast(0L)
        val passedIds = if (current.bakeStage == BakeStage.BULK_FERMENTATION) {
            ScalingCalculator.scaledBulkSteps(current.flourGrams, current.loafCount)
                .filter { elapsedMs >= it.offsetMs }
                .map { it.id }
                .toSet()
        } else {
            emptySet()
        }
        val formatted = "%02d:%02d".format(Locale.US, hour, minute)

        viewModelScope.launch {
            AlarmPlaybackService.stop(app)
            val updated = dataStore.updateState { s ->
                s.copy(
                    status = if (elapsedMs >= stageDurationMs) TimerStatus.FINISHED else TimerStatus.RUNNING,
                    startTimestamp = candidateMs,
                    pausedElapsedMs = elapsedMs.coerceAtMost(stageDurationMs),
                    triggeredIds = passedIds,
                    activeAlertId = null
                )
            }
            if (updated.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForState(updated, now)
            } else {
                alarmScheduler.cancelBakeAlarms()
            }
            emitToast(tr.toastTimeSet(formatted))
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
        }
    }

    fun acknowledgeActiveAlert() {
        val current = state.value
        val alertId = current.activeAlertId ?: return
        val tr = Strings.forLang(current.lang)

        AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.copy(
                    checkedIds = s.checkedIds + alertId,
                    activeAlertId = null
                )
            }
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

    fun testSound() {
        val tr = Strings.forLang(state.value.lang)
        viewModelScope.launch {
            if (state.value.muted) {
                dataStore.updateState { it.copy(muted = false) }
            }
            AlarmTonePlayer.playTestChime(isFinal = false)
            emitToast(tr.toastSoundTested)
        }
    }

    fun performReset() {
        val tr = Strings.forLang(state.value.lang)
        alarmScheduler.cancelBakeAlarms()
        AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.copy(
                    bakeStage = BakeStage.BULK_FERMENTATION,
                    ovenPhase = OvenPhase.CLOSED,
                    fridgeStartTimestamp = null,
                    accumulatedPrepMs = 0L,
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
            emitToast(tr.toastReset)
        }
    }

    fun notifyAlreadyZero() {
        val tr = Strings.forLang(state.value.lang)
        emitToast(tr.toastAlreadyZero)
    }

    private fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }
}
