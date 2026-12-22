package com.sourdough.timer.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.resolveAlarmTarget
import kotlin.concurrent.thread

class AlarmPlaybackService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var fallbackLoopRunning = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val autoStopRunnable = Runnable {
        stopPlaybackOnly()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val safeIntent = intent ?: run {
            stopSelf()
            return START_NOT_STICKY
        }

        if (safeIntent.action == ACTION_STOP) {
            stopAlarmAndSelf()
            return START_NOT_STICKY
        }

        val targetId = safeIntent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        val flourGrams = safeIntent.getIntExtra(EXTRA_FLOUR_GRAMS, ScalingCalculator.DEFAULT_FLOUR_GRAMS)
        val loafCount = safeIntent.getIntExtra(EXTRA_LOAF_COUNT, ScalingCalculator.DEFAULT_LOAF_COUNT)
        val target = resolveAlarmTarget(
            targetId,
            SourdoughState(flourGrams = flourGrams, loafCount = loafCount)
        )
        if (target == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val scheduledAtMs = safeIntent.getLongExtra(
            NotificationHelper.EXTRA_SCHEDULED_AT,
            System.currentTimeMillis()
        )
        val muted = safeIntent.getBooleanExtra(NotificationHelper.EXTRA_MUTED, false)
        val lang = AppLanguage.fromCode(safeIntent.getStringExtra(NotificationHelper.EXTRA_LANG))

        val notification = NotificationHelper.buildAlarmNotification(
            context = this,
            target = target,
            scheduledAtMs = scheduledAtMs,
            lang = lang,
            muted = muted,
            audioHandledByService = !muted
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.ALARM_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NotificationHelper.ALARM_NOTIFICATION_ID, notification)
        }

        stopPlaybackOnly()
        if (!muted) {
            startAlarmAudio(isFinal = target.playsFinalChime)
            startVibration()
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, AUTO_SILENCE_MS)
        }

        return START_NOT_STICKY
    }

    private fun startAlarmAudio(isFinal: Boolean) {
        val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (alarmUri != null) {
            try {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@AlarmPlaybackService, alarmUri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                return
            } catch (_: Exception) {
                mediaPlayer?.release()
                mediaPlayer = null
            }
        }

        // Synthesized fallback loop if system has no default alarm ringtone
        fallbackLoopRunning = true
        thread(name = "SourdoughFallbackAlarmLoop", isDaemon = true) {
            while (fallbackLoopRunning) {
                AlarmTonePlayer.playChimeSync(isFinal)
                for (i in 0 until 25) {
                    if (!fallbackLoopRunning) break
                    try {
                        Thread.sleep(100)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        }
    }

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = vib
        if (!vib.hasVibrator()) return

        val effect = VibrationEffect.createWaveform(
            longArrayOf(0, 500, 300, 500, 700),
            0
        )
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            @Suppress("DEPRECATION")
            vib.vibrate(effect, audioAttrs)
        } catch (_: Exception) {
            vib.vibrate(effect)
        }
    }

    private fun stopPlaybackOnly() {
        mainHandler.removeCallbacks(autoStopRunnable)
        fallbackLoopRunning = false
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    private fun stopAlarmAndSelf() {
        stopPlaybackOnly()
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationHelper.cancelAlarmNotification(this)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.sourdough.timer.alarm.ACTION_START"
        const val ACTION_STOP = "com.sourdough.timer.alarm.ACTION_STOP"
        const val EXTRA_FLOUR_GRAMS = "extra_flour_grams"
        const val EXTRA_LOAF_COUNT = "extra_loaf_count"
        private const val AUTO_SILENCE_MS = 5 * 60_000L

        fun start(
            context: Context,
            stepId: Int,
            scheduledAtMs: Long,
            muted: Boolean,
            lang: AppLanguage,
            flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
            loafCount: Int = ScalingCalculator.DEFAULT_LOAF_COUNT
        ) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_START
                putExtra(NotificationHelper.EXTRA_STEP_ID, stepId)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_AT, scheduledAtMs)
                putExtra(NotificationHelper.EXTRA_MUTED, muted)
                putExtra(NotificationHelper.EXTRA_LANG, lang.code)
                putExtra(EXTRA_FLOUR_GRAMS, flourGrams)
                putExtra(EXTRA_LOAF_COUNT, loafCount)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.stopService(intent)
            } catch (_: Exception) {
            }
            NotificationHelper.cancelAlarmNotification(context)
        }
    }
}
