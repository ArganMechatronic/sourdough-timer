package com.sourdough.timer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.AlarmTonePlayer
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.FERMENTATION_STEPS
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimerStatus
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
        if (current.status != TimerStatus.RUNNING || current.startTimestamp == null) return

        val elapsed = current.elapsedMs(now)
        val newlyDue = FERMENTATION_STEPS.filter { step ->
            elapsed >= step.offsetMs && step.id !in current.triggeredIds
        }

        if (newlyDue.isEmpty() && elapsed < TOTAL_MS) return

        val latestDue = newlyDue.lastOrNull()
        val updated = dataStore.updateState { s ->
            if (s.status != TimerStatus.RUNNING) return@updateState s
            val newTriggered = s.triggeredIds + newlyDue.map { it.id }
            val nextAlertId = if (latestDue != null && latestDue.id !in s.checkedIds) {
                latestDue.id
            } else {
                s.activeAlertId
            }
            if (elapsed >= TOTAL_MS) {
                s.copy(
                    status = TimerStatus.FINISHED,
                    pausedElapsedMs = TOTAL_MS,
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
            val scheduledAt = (updated.startTimestamp ?: now) + latestDue.offsetMs
            try {
                AlarmPlaybackService.start(
                    context = app,
                    stepId = latestDue.id,
                    scheduledAtMs = scheduledAt,
                    muted = updated.muted,
                    lang = updated.lang
                )
            } catch (_: Exception) {
                NotificationHelper.showFallbackNotification(
                    context = app,
                    step = latestDue,
                    scheduledAtMs = scheduledAt,
                    lang = updated.lang,
                    muted = updated.muted
                )
            }
        }
        syncOngoingBakeNotification(updated, now)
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

    fun setScale(scale: Int) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(scale = if (scale == 2) 2 else 1) }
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
                    emitToast(tr.toastStarted)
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
                    val elapsed = current.elapsedMs(now).coerceIn(0L, TOTAL_MS)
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

    fun shiftStartEarlier(minutes: Int) {
        val current = state.value
        if (current.status == TimerStatus.FINISHED) return

        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        val shiftMs = minutes * 60_000L

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                val nextStatus: TimerStatus
                val nextStart: Long
                val nextPausedElapsed: Long

                when (s.status) {
                    TimerStatus.IDLE -> {
                        nextStart = now - shiftMs
                        nextPausedElapsed = shiftMs.coerceAtMost(TOTAL_MS)
                        nextStatus = if (shiftMs >= TOTAL_MS) TimerStatus.FINISHED else TimerStatus.RUNNING
                    }
                    TimerStatus.RUNNING -> {
                        val shiftedStart = (s.startTimestamp ?: now) - shiftMs
                        val elapsed = (now - shiftedStart).coerceAtLeast(0L)
                        nextStart = shiftedStart
                        nextPausedElapsed = elapsed.coerceAtMost(TOTAL_MS)
                        nextStatus = if (elapsed >= TOTAL_MS) TimerStatus.FINISHED else TimerStatus.RUNNING
                    }
                    TimerStatus.PAUSED -> {
                        val newElapsed = (s.pausedElapsedMs + shiftMs).coerceAtMost(TOTAL_MS)
                        nextStart = now - newElapsed
                        nextPausedElapsed = newElapsed
                        nextStatus = if (newElapsed >= TOTAL_MS) TimerStatus.FINISHED else TimerStatus.PAUSED
                    }
                    TimerStatus.FINISHED -> return@updateState s
                }

                val effectiveElapsed = if (nextStatus == TimerStatus.RUNNING) {
                    (now - nextStart).coerceAtLeast(0L)
                } else {
                    nextPausedElapsed
                }

                // Mark already-passed steps as triggered so they don't fire retroactively
                val passedIds = FERMENTATION_STEPS
                    .filter { effectiveElapsed >= it.offsetMs }
                    .map { it.id }
                    .toSet()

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
            syncOngoingBakeNotification(updated, now)
            emitToast(tr.toastShifted(minutes))
        }
    }

    fun applyCustomStartTime(hour: Int, minute: Int) {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()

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
        val passedIds = FERMENTATION_STEPS
            .filter { elapsedMs >= it.offsetMs }
            .map { it.id }
            .toSet()
        val formatted = "%02d:%02d".format(Locale.US, hour, minute)

        viewModelScope.launch {
            AlarmPlaybackService.stop(app)
            val updated = dataStore.updateState { s ->
                s.copy(
                    status = if (elapsedMs >= TOTAL_MS) TimerStatus.FINISHED else TimerStatus.RUNNING,
                    startTimestamp = candidateMs,
                    pausedElapsedMs = elapsedMs.coerceAtMost(TOTAL_MS),
                    triggeredIds = passedIds,
                    activeAlertId = null
                )
            }
            if (updated.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForState(updated, now)
            } else {
                alarmScheduler.cancelBakeAlarms()
            }
            syncOngoingBakeNotification(updated, now)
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
            syncOngoingBakeNotification(updated)
        }
    }

    fun acknowledgeActiveAlert() {
        val current = state.value
        val alertId = current.activeAlertId ?: return
        val tr = Strings.forLang(current.lang)

        AlarmPlaybackService.stop(app)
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
                val formatted = "%02d:%02d".format(Locale.US, safeHour, safeMinute)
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
            val updated = dataStore.updateState { s ->
                s.copy(
                    status = TimerStatus.IDLE,
                    startTimestamp = null,
                    pausedElapsedMs = 0L,
                    checkedIds = emptySet(),
                    triggeredIds = emptySet(),
                    activeAlertId = null
                )
            }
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
