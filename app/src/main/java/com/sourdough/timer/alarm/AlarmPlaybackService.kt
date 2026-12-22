package com.sourdough.timer.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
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
import com.sourdough.timer.data.SourdoughDataStore
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.resolveAlarmTarget
import kotlinx.coroutines.runBlocking
import kotlin.concurrent.thread

class AlarmPlaybackService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var activeRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var fallbackLoopRunning = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioFocusLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val audioManager: AudioManager by lazy {
        getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                mainHandler.post { stopAlarmAndSelf() }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Ignore transient/ducking so the sourdough alarm remains audible.
            }
        }
    }

    private val autoStopRunnable = Runnable {
        stopPlaybackOnly()
        abandonAlarmAudioFocus()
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
        val bakeId = safeIntent.getStringExtra(NotificationHelper.EXTRA_BAKE_ID)
        val bakeName = safeIntent.getStringExtra(NotificationHelper.EXTRA_BAKE_NAME)
        val customRingtoneUri = if (safeIntent.hasExtra(EXTRA_RINGTONE_URI)) {
            safeIntent.getStringExtra(EXTRA_RINGTONE_URI)
        } else {
            try {
                runBlocking {
                    SourdoughDataStore(applicationContext).getCurrentState().alarmRingtoneUri
                }
            } catch (_: Exception) {
                null
            }
        }

        val notification = NotificationHelper.buildAlarmNotification(
            context = this,
            target = target,
            scheduledAtMs = scheduledAtMs,
            lang = lang,
            muted = muted,
            audioHandledByService = !muted,
            bakeId = bakeId,
            bakeName = bakeName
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
            requestAlarmAudioFocus()
            startAlarmAudio(isFinal = target.playsFinalChime, customRingtoneUri = customRingtoneUri)
            startVibration()
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, AUTO_SILENCE_MS)
        } else if (target.isOvenSafetyAlarm) {
            // Even when sound is muted, keep physical vibration active for oven safety alerts.
            startVibration()
            mainHandler.removeCallbacks(autoStopRunnable)
            mainHandler.postDelayed(autoStopRunnable, AUTO_SILENCE_MS)
        }

        return START_NOT_STICKY
    }

    private fun requestAlarmAudioFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(true)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusChangeListener, mainHandler)
            .build()

        synchronized(audioFocusLock) {
            val previous = audioFocusRequest
            if (previous != null) {
                try {
                    audioManager.abandonAudioFocusRequest(previous)
                } catch (_: Exception) {
                }
            }
            audioFocusRequest = focusReq
        }

        try {
            // Even if requestAudioFocus returns AUDIOFOCUS_REQUEST_FAILED, proceed to play
            // alarm audio as a safety fallback so baking alerts are never silently dropped.
            audioManager.requestAudioFocus(focusReq)
        } catch (_: Exception) {
            // Safety fallback: continue playing alarm audio.
        }
    }

    private fun abandonAlarmAudioFocus() {
        val toAbandon = synchronized(audioFocusLock) {
            val current = audioFocusRequest
            audioFocusRequest = null
            current
        } ?: return

        try {
            audioManager.abandonAudioFocusRequest(toAbandon)
        } catch (_: Exception) {
        }
    }

    private fun startAlarmAudio(isFinal: Boolean, customRingtoneUri: String?) {
        val customUri = customRingtoneUri?.takeIf { it.isNotBlank() }?.let { raw ->
            try {
                Uri.parse(raw)
            } catch (_: Exception) {
                null
            }
        }
        if (customUri != null && tryPlayRingtoneUri(customUri)) {
            return
        }

        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (defaultUri != null && tryPlayRingtoneUri(defaultUri)) {
            return
        }

        // Synthesized fallback loop if system has no playable alarm ringtone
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

    private fun tryPlayRingtoneUri(uri: Uri): Boolean {
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmPlaybackService, uri)
                isLooping = true
                prepare()
                start()
            }
            mediaPlayer = player
            return true
        } catch (_: Exception) {
            mediaPlayer?.release()
            mediaPlayer = null
        }

        return try {
            val ringtone = RingtoneManager.getRingtone(this@AlarmPlaybackService, uri)
            if (ringtone != null) {
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.isLooping = true
                }
                ringtone.play()
                activeRingtone = ringtone
                true
            } else {
                false
            }
        } catch (_: Exception) {
            activeRingtone = null
            false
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
            activeRingtone?.stop()
        } catch (_: Exception) {
        }
        activeRingtone = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null

        abandonAlarmAudioFocus()
    }

    private fun stopAlarmAndSelf() {
        stopPlaybackOnly()
        abandonAlarmAudioFocus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        NotificationHelper.cancelAlarmNotification(this)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        abandonAlarmAudioFocus()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.sourdough.timer.alarm.ACTION_START"
        const val ACTION_STOP = "com.sourdough.timer.alarm.ACTION_STOP"
        const val EXTRA_FLOUR_GRAMS = "extra_flour_grams"
        const val EXTRA_LOAF_COUNT = "extra_loaf_count"
        const val EXTRA_RINGTONE_URI = "extra_ringtone_uri"
        private const val AUTO_SILENCE_MS = 5 * 60_000L

        fun start(
            context: Context,
            stepId: Int,
            scheduledAtMs: Long,
            muted: Boolean,
            lang: AppLanguage,
            flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
            loafCount: Int = ScalingCalculator.DEFAULT_LOAF_COUNT,
            bakeId: String? = null,
            bakeName: String? = null,
            ringtoneUri: String? = null
        ) {
            val intent = Intent(context, AlarmPlaybackService::class.java).apply {
                action = ACTION_START
                putExtra(NotificationHelper.EXTRA_STEP_ID, stepId)
                putExtra(NotificationHelper.EXTRA_SCHEDULED_AT, scheduledAtMs)
                putExtra(NotificationHelper.EXTRA_MUTED, muted)
                putExtra(NotificationHelper.EXTRA_LANG, lang.code)
                putExtra(EXTRA_FLOUR_GRAMS, flourGrams)
                putExtra(EXTRA_LOAF_COUNT, loafCount)
                putExtra(EXTRA_RINGTONE_URI, ringtoneUri)
                if (!bakeId.isNullOrBlank()) putExtra(NotificationHelper.EXTRA_BAKE_ID, bakeId)
                if (!bakeName.isNullOrBlank()) putExtra(NotificationHelper.EXTRA_BAKE_NAME, bakeName)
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
