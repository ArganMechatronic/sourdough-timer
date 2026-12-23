package com.sourdough.timer.alarm

import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TOTAL_MS
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.Strings

data class OngoingBakeSummary(
    val isActive: Boolean,
    val isRunning: Boolean,
    val title: String,
    val subtitle: String,
    val elapsedMs: Long,
    val totalMs: Long,
    val usesChronometer: Boolean = false,
    val lang: AppLanguage = AppLanguage.FR,
    val startTimestampMs: Long = 0L,
    val bakeId: String = BakeSession.DEFAULT_BAKE_ID,
    val allowNotificationPause: Boolean = true,
    val bakeName: String = "",
    val stageName: String = "",
    val timerDisplayMs: Long = 0L,
    val isCountdown: Boolean = false
)

fun buildOngoingBakeSummaryForBake(
    bake: BakeSession,
    lang: AppLanguage,
    nowMs: Long
): OngoingBakeSummary {
    val tr = Strings.forLang(lang)
    val bakeName = bake.displayName(lang)

    when (bake.bakeStage) {
        BakeStage.PREPARATION -> {
            val totalMs = BakeAlarmTarget.AUTOLYSE_DURATION_MS
            if (bake.status == TimerStatus.IDLE || bake.status == TimerStatus.FINISHED) {
                return OngoingBakeSummary(
                    isActive = false,
                    isRunning = false,
                    title = "",
                    subtitle = "",
                    elapsedMs = 0L,
                    totalMs = totalMs,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.autolyseTitle,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            val isRunning = bake.status == TimerStatus.RUNNING
            val elapsed = bake.currentStageElapsedMs(nowMs)
            val baseStartTs = bake.effectiveStartTimestamp(nowMs)
            val subtitle = if (!isRunning) {
                tr.ongoingPausedSubtitle
            } else {
                tr.ongoingAutolyseSubtitle(TimeFormatting.formatClock(baseStartTs + totalMs))
            }
            return OngoingBakeSummary(
                isActive = true,
                isRunning = isRunning,
                title = tr.ongoingTitle,
                subtitle = subtitle,
                elapsedMs = elapsed,
                totalMs = totalMs,
                usesChronometer = false,
                lang = lang,
                startTimestampMs = baseStartTs,
                bakeId = bake.id,
                bakeName = bakeName,
                stageName = tr.autolyseTitle,
                timerDisplayMs = (totalMs - elapsed).coerceAtLeast(0L),
                isCountdown = true
            )
        }

        BakeStage.COLD_PROOF -> {
            val fridgeStart = bake.fridgeStartTimestamp
            if (fridgeStart == null || bake.status == TimerStatus.IDLE) {
                return OngoingBakeSummary(
                    isActive = true,
                    isRunning = false,
                    title = tr.ongoingTitle,
                    subtitle = tr.ongoingSecondShapingSubtitle,
                    elapsedMs = 0L,
                    totalMs = 0L,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.secondShapingTitle,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            val elapsed = bake.fridgeElapsedMs(nowMs)
            return OngoingBakeSummary(
                isActive = true,
                isRunning = true,
                title = tr.ongoingTitle,
                subtitle = tr.ongoingColdProofSubtitle,
                elapsedMs = elapsed,
                totalMs = 0L,
                usesChronometer = true,
                lang = lang,
                startTimestampMs = fridgeStart,
                bakeId = bake.id,
                bakeName = bakeName,
                stageName = tr.coldProofTitle,
                timerDisplayMs = elapsed,
                isCountdown = false
            )
        }

        BakeStage.BULK_FERMENTATION -> {
            val totalMs = bake.currentStageDurationMs().takeIf { it > 0L } ?: TOTAL_MS
            if (bake.status == TimerStatus.IDLE || bake.status == TimerStatus.FINISHED) {
                return OngoingBakeSummary(
                    isActive = false,
                    isRunning = false,
                    title = "",
                    subtitle = "",
                    elapsedMs = 0L,
                    totalMs = totalMs,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.stageBulkShort,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            val isRunning = bake.status == TimerStatus.RUNNING
            val elapsed = bake.currentStageElapsedMs(nowMs)
            val baseStartTs = bake.effectiveStartTimestamp(nowMs)
            val nextStep = bake.nextPendingScaledStep(nowMs)
            val timerDisplayMs = if (nextStep != null) {
                (nextStep.offsetMs - elapsed).coerceAtLeast(0L)
            } else {
                (totalMs - elapsed).coerceAtLeast(0L)
            }
            val subtitle = when {
                !isRunning -> tr.ongoingPausedSubtitle
                nextStep != null -> tr.ongoingNextStepSubtitle(
                    nextStep.name(lang),
                    TimeFormatting.formatClock(baseStartTs + nextStep.offsetMs)
                )
                else -> tr.ongoingInProgress
            }
            return OngoingBakeSummary(
                isActive = true,
                isRunning = isRunning,
                title = tr.ongoingTitle,
                subtitle = subtitle,
                elapsedMs = elapsed,
                totalMs = totalMs,
                usesChronometer = false,
                lang = lang,
                startTimestampMs = baseStartTs,
                bakeId = bake.id,
                bakeName = bakeName,
                stageName = tr.stageBulkShort,
                timerDisplayMs = timerDisplayMs,
                isCountdown = true
            )
        }

        BakeStage.FIRST_SHAPING -> {
            val totalMs = bake.currentStageDurationMs()
            if (bake.status == TimerStatus.IDLE || bake.status == TimerStatus.FINISHED) {
                return OngoingBakeSummary(
                    isActive = false,
                    isRunning = false,
                    title = "",
                    subtitle = "",
                    elapsedMs = 0L,
                    totalMs = totalMs,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.firstShapingTitle,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            val isRunning = bake.status == TimerStatus.RUNNING
            val elapsed = bake.currentStageElapsedMs(nowMs)
            val baseStartTs = bake.effectiveStartTimestamp(nowMs)
            val subtitle = if (!isRunning) {
                tr.ongoingPausedSubtitle
            } else {
                tr.ongoingFirstShapingSubtitle(TimeFormatting.formatClock(baseStartTs + totalMs))
            }
            return OngoingBakeSummary(
                isActive = true,
                isRunning = isRunning,
                title = tr.ongoingTitle,
                subtitle = subtitle,
                elapsedMs = elapsed,
                totalMs = totalMs,
                usesChronometer = false,
                lang = lang,
                startTimestampMs = baseStartTs,
                bakeId = bake.id,
                bakeName = bakeName,
                stageName = tr.firstShapingTitle,
                timerDisplayMs = (totalMs - elapsed).coerceAtLeast(0L),
                isCountdown = true
            )
        }

        BakeStage.BAKING -> {
            val tm = ScalingCalculator.timings(bake.flourGrams, bake.loafCount)
            val totalMs = tm.totalBakingDurationMs
            if (bake.status == TimerStatus.IDLE) {
                return OngoingBakeSummary(
                    isActive = false,
                    isRunning = false,
                    title = "",
                    subtitle = "",
                    elapsedMs = 0L,
                    totalMs = totalMs,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.bakingTitle,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            if (bake.status == TimerStatus.FINISHED) {
                val startTs = bake.startTimestamp
                val unconfirmed = BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds
                return if (startTs != null && unconfirmed) {
                    val finishedAtMs = startTs + totalMs
                    val overtimeMs = bake.ovenOvertimeMs(nowMs)
                    OngoingBakeSummary(
                        isActive = true,
                        isRunning = true,
                        title = tr.ongoingTitle,
                        subtitle = tr.ongoingOvenOvertimeSubtitle,
                        elapsedMs = overtimeMs,
                        totalMs = 0L,
                        usesChronometer = true,
                        lang = lang,
                        startTimestampMs = finishedAtMs,
                        bakeId = bake.id,
                        allowNotificationPause = false,
                        bakeName = bakeName,
                        stageName = tr.bakingTitle,
                        timerDisplayMs = overtimeMs,
                        isCountdown = false
                    )
                } else {
                    OngoingBakeSummary(
                        isActive = false,
                        isRunning = false,
                        title = "",
                        subtitle = "",
                        elapsedMs = 0L,
                        totalMs = totalMs,
                        usesChronometer = false,
                        lang = lang,
                        startTimestampMs = 0L,
                        bakeId = bake.id,
                        bakeName = bakeName,
                        stageName = tr.bakingTitle,
                        timerDisplayMs = 0L,
                        isCountdown = false
                    )
                }
            }
            val isRunning = bake.status == TimerStatus.RUNNING
            val elapsed = bake.currentStageElapsedMs(nowMs)
            val baseStartTs = bake.effectiveStartTimestamp(nowMs)
            val livePhase = bake.currentOvenPhase(nowMs)
            val phaseLabel = when (livePhase) {
                OvenPhase.CLOSED -> tr.ovenPhaseClosedLabel
                OvenPhase.OPEN -> tr.ovenPhaseOpenLabel
                OvenPhase.UPSIDE_DOWN -> tr.ovenPhaseUpsideDownLabel
            }
            val phaseRemainingMs = (tm.ovenPhaseEndOffsetMs(livePhase) - elapsed).coerceAtLeast(0L)
            val subtitle = if (!isRunning) {
                tr.ongoingPausedSubtitle
            } else {
                tr.ongoingOvenPhaseSubtitle(
                    phaseLabel,
                    tm.ovenTempC(livePhase),
                    TimeFormatting.formatClock(baseStartTs + tm.ovenPhaseEndOffsetMs(livePhase))
                )
            }
            return OngoingBakeSummary(
                isActive = true,
                isRunning = isRunning,
                title = tr.ongoingTitle,
                subtitle = subtitle,
                elapsedMs = elapsed,
                totalMs = totalMs,
                usesChronometer = false,
                lang = lang,
                startTimestampMs = baseStartTs,
                bakeId = bake.id,
                allowNotificationPause = !isRunning,
                bakeName = bakeName,
                stageName = tr.bakingTitle,
                timerDisplayMs = phaseRemainingMs,
                isCountdown = true
            )
        }

        BakeStage.COMPLETED -> {
            val totalMs = bake.currentStageDurationMs()
            if (bake.status == TimerStatus.IDLE || bake.status == TimerStatus.FINISHED) {
                return OngoingBakeSummary(
                    isActive = false,
                    isRunning = false,
                    title = "",
                    subtitle = "",
                    elapsedMs = 0L,
                    totalMs = totalMs,
                    usesChronometer = false,
                    lang = lang,
                    startTimestampMs = 0L,
                    bakeId = bake.id,
                    bakeName = bakeName,
                    stageName = tr.statusCoolingRunning,
                    timerDisplayMs = 0L,
                    isCountdown = false
                )
            }
            val isRunning = bake.status == TimerStatus.RUNNING
            val elapsed = bake.currentStageElapsedMs(nowMs)
            val baseStartTs = bake.effectiveStartTimestamp(nowMs)
            val subtitle = if (!isRunning) {
                tr.ongoingPausedSubtitle
            } else {
                tr.ongoingCoolingSubtitle(TimeFormatting.formatClock(baseStartTs + totalMs))
            }
            return OngoingBakeSummary(
                isActive = true,
                isRunning = isRunning,
                title = tr.ongoingTitle,
                subtitle = subtitle,
                elapsedMs = elapsed,
                totalMs = totalMs,
                usesChronometer = false,
                lang = lang,
                startTimestampMs = baseStartTs,
                bakeId = bake.id,
                bakeName = bakeName,
                stageName = tr.statusCoolingRunning,
                timerDisplayMs = (totalMs - elapsed).coerceAtLeast(0L),
                isCountdown = true
            )
        }
    }
}

private fun ongoingPriorityRank(bake: BakeSession, nowMs: Long): Long {
    // Lower score = higher priority in the ongoing notification bar
    return when {
        bake.bakeStage == BakeStage.BAKING && bake.status == TimerStatus.FINISHED -> 0L
        bake.bakeStage == BakeStage.BAKING && bake.status == TimerStatus.RUNNING ->
            1_000_000L + (bake.currentStageDurationMs() - bake.currentStageElapsedMs(nowMs)).coerceAtLeast(0L)
        bake.status == TimerStatus.RUNNING && bake.bakeStage != BakeStage.COLD_PROOF ->
            2_000_000_000L + (bake.currentStageDurationMs() - bake.currentStageElapsedMs(nowMs)).coerceAtLeast(0L)
        bake.bakeStage == BakeStage.COLD_PROOF -> 3_000_000_000L
        else -> 4_000_000_000L
    }
}

fun buildOngoingBakeSummary(state: SourdoughState, nowMs: Long): OngoingBakeSummary {
    val bakes = state.safeBakes
    if (bakes.size == 1) {
        return buildOngoingBakeSummaryForBake(bakes.first(), state.lang, nowMs)
    }

    val activePairs = bakes.map { bake ->
        bake to buildOngoingBakeSummaryForBake(bake, state.lang, nowMs)
    }.filter { it.second.isActive }

    if (activePairs.isEmpty()) {
        return buildOngoingBakeSummaryForBake(state.activeBake, state.lang, nowMs)
    }

    val (leadBake, leadSummary) = activePairs.firstOrNull { (bake, _) ->
        bake.bakeStage == BakeStage.BAKING && bake.status == TimerStatus.FINISHED
    } ?: activePairs.firstOrNull { (bake, _) ->
        bake.id == state.activeBake.id
    } ?: activePairs.minBy { (bake, _) -> ongoingPriorityRank(bake, nowMs) }
    val othersCount = activePairs.size - 1
    val leadName = leadBake.displayName(state.lang)
    val multiTitle = if (othersCount > 0) {
        if (state.lang == AppLanguage.FR) {
            "$leadName • +$othersCount autre${if (othersCount > 1) "s" else ""}"
        } else {
            "$leadName • +$othersCount active"
        }
    } else {
        "$leadName • ${leadSummary.title}"
    }
    return leadSummary.copy(title = multiTitle)
}

/**
 * App-scoped manager for the ongoing bake MediaSession.
 *
 * Strictly display/transport-control only: NEVER requests AudioManager audio focus
 * so active user media/video keeps playing uninterrupted while a bake is in progress.
 */
class BakeMediaSessionManager(private val appContext: Context) {

    private val lock = Any()
    private var mediaSession: MediaSession? = null
    @Volatile
    private var currentBakeId: String = BakeSession.DEFAULT_BAKE_ID

    fun updateOrRelease(summary: OngoingBakeSummary): MediaSession.Token? {
        synchronized(lock) {
            if (!summary.isActive) {
                releaseInternal()
                return null
            }

            currentBakeId = summary.bakeId
            val session = mediaSession ?: MediaSession(appContext, SESSION_TAG).apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        dispatchTogglePauseBroadcast(expectedRunning = false)
                    }

                    override fun onPause() {
                        dispatchTogglePauseBroadcast(expectedRunning = true)
                    }
                })
                isActive = true
                mediaSession = this
            }

            val metadataBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, summary.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, summary.subtitle)
            if (!summary.usesChronometer && summary.totalMs > 0L) {
                metadataBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, summary.totalMs)
            }
            session.setMetadata(metadataBuilder.build())

            val playbackStateCode = if (summary.isRunning) {
                PlaybackState.STATE_PLAYING
            } else {
                PlaybackState.STATE_PAUSED
            }
            val playbackSpeed = if (summary.isRunning) 1.0f else 0.0f
            val actions = if (summary.isRunning && !summary.allowNotificationPause) {
                0L
            } else {
                PlaybackState.ACTION_PLAY_PAUSE or
                    PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE
            }

            val playbackState = PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    playbackStateCode,
                    summary.elapsedMs.coerceAtLeast(0L),
                    playbackSpeed,
                    SystemClock.elapsedRealtime()
                )
                .build()
            session.setPlaybackState(playbackState)

            if (!session.isActive) {
                session.isActive = true
            }
            return session.sessionToken
        }
    }

    fun release() {
        synchronized(lock) {
            releaseInternal()
        }
    }

    private fun releaseInternal() {
        val existing = mediaSession ?: return
        try {
            existing.isActive = false
            existing.release()
        } catch (_: Exception) {
        }
        mediaSession = null
    }

    private fun dispatchTogglePauseBroadcast(expectedRunning: Boolean) {
        val intent = Intent(appContext, AlarmActionReceiver::class.java).apply {
            action = NotificationHelper.ACTION_TOGGLE_PAUSE_FROM_NOTIF
            putExtra(NotificationHelper.EXTRA_EXPECTED_RUNNING, expectedRunning)
            putExtra(NotificationHelper.EXTRA_BAKE_ID, currentBakeId)
        }
        appContext.sendBroadcast(intent)
    }

    companion object {
        private const val SESSION_TAG = "SourdoughBakeSession"
    }
}
