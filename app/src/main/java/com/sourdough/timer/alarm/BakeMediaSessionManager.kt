package com.sourdough.timer.alarm

import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.SystemClock
import com.sourdough.timer.data.AppLanguage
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
    val startTimestampMs: Long = 0L
)

fun buildOngoingBakeSummary(state: SourdoughState, nowMs: Long): OngoingBakeSummary {
    if (state.status == TimerStatus.IDLE || state.status == TimerStatus.FINISHED) {
        return OngoingBakeSummary(
            isActive = false,
            isRunning = false,
            title = "",
            subtitle = "",
            elapsedMs = 0L,
            totalMs = TOTAL_MS,
            usesChronometer = false,
            lang = state.lang,
            startTimestampMs = 0L
        )
    }

    val isRunning = state.status == TimerStatus.RUNNING
    val elapsed = state.elapsedMs(nowMs)
    val baseStartTs = state.effectiveStartTimestamp(nowMs)
    val tr = Strings.forLang(state.lang)
    val nextStep = state.nextPendingStep(nowMs)
    val subtitle = when {
        !isRunning -> tr.ongoingPausedSubtitle
        nextStep != null -> tr.ongoingNextStepSubtitle(
            nextStep.name(state.lang),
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
        totalMs = TOTAL_MS,
        usesChronometer = false,
        lang = state.lang,
        startTimestampMs = baseStartTs
    )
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

    fun updateOrRelease(summary: OngoingBakeSummary): MediaSession.Token? {
        synchronized(lock) {
            if (!summary.isActive) {
                releaseInternal()
                return null
            }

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
            val actions = PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE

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
        }
        appContext.sendBroadcast(intent)
    }

    companion object {
        private const val SESSION_TAG = "SourdoughBakeSession"
    }
}
