package com.sourdough.timer.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sourdough.timer.R
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.AlarmActivity
import com.sourdough.timer.ui.MainActivity

object NotificationHelper {
    const val ALARM_CHANNEL_ID = "sourdough_alarm_channel_v1"
    const val SILENT_ALARM_CHANNEL_ID = "sourdough_silent_alarm_channel_v1"
    const val ONGOING_BAKE_CHANNEL_ID = "sourdough_ongoing_bake_v1"
    const val FEED_REMINDER_CHANNEL_ID = "sourdough_feed_reminder_v1"

    const val ALARM_NOTIFICATION_ID = 7001
    const val ONGOING_BAKE_NOTIFICATION_ID = 7002
    const val FEED_REMINDER_NOTIFICATION_ID = 7003

    const val ACTION_ALARM_TRIGGER = "com.sourdough.timer.ACTION_ALARM_TRIGGER"
    const val ACTION_ACK_STEP = "com.sourdough.timer.ACTION_ACK_STEP"
    const val ACTION_SILENCE_ALARM = "com.sourdough.timer.ACTION_SILENCE_ALARM"
    const val ACTION_TOGGLE_PAUSE_FROM_NOTIF = "com.sourdough.timer.ACTION_TOGGLE_PAUSE_FROM_NOTIF"
    const val ACTION_DISMISS_FEED_REMINDER = "com.sourdough.timer.ACTION_DISMISS_FEED_REMINDER"

    const val EXTRA_STEP_ID = "extra_step_id"
    const val EXTRA_SCHEDULED_AT = "extra_scheduled_at"
    const val EXTRA_MUTED = "extra_muted"
    const val EXTRA_LANG = "extra_lang"
    const val EXTRA_EXPECTED_RUNNING = "extra_expected_running"
    const val EXTRA_BAKE_ID = "extra_bake_id"
    const val EXTRA_BAKE_NAME = "extra_bake_name"

    private val VIBRATION_PATTERN = longArrayOf(0, 500, 250, 500, 250, 700)

    fun ensureChannels(context: Context, lang: AppLanguage = AppLanguage.FR) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val tr = Strings.forLang(lang)

        val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val alarmChannel = NotificationChannel(
            ALARM_CHANNEL_ID,
            tr.notificationChannelName,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = tr.notificationChannelDesc
            enableVibration(true)
            vibrationPattern = VIBRATION_PATTERN
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            setSound(alarmSoundUri, audioAttrs)
        }
        manager.createNotificationChannel(alarmChannel)

        val silentChannel = NotificationChannel(
            SILENT_ALARM_CHANNEL_ID,
            tr.notificationSilentChannelName,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = tr.notificationChannelDesc
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
        }
        manager.createNotificationChannel(silentChannel)

        val ongoingChannel = NotificationChannel(
            ONGOING_BAKE_CHANNEL_ID,
            tr.ongoingChannelName,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = tr.ongoingChannelDesc
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            setShowBadge(false)
        }
        manager.createNotificationChannel(ongoingChannel)

        val feedReminderChannel = NotificationChannel(
            FEED_REMINDER_CHANNEL_ID,
            tr.feedReminderChannelName,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = tr.feedReminderChannelDesc
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(feedReminderChannel)
    }

    fun canPostNotifications(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun buildAlarmNotification(
        context: Context,
        target: BakeAlarmTarget,
        scheduledAtMs: Long,
        lang: AppLanguage,
        muted: Boolean,
        audioHandledByService: Boolean,
        bakeId: String? = null,
        bakeName: String? = null
    ): Notification {
        ensureChannels(context, lang)
        val tr = Strings.forLang(lang)
        val channelId = if (muted) SILENT_ALARM_CHANNEL_ID else ALARM_CHANNEL_ID

        val rawTitle = target.alertTitle(lang, tr)
        val title = if (!bakeName.isNullOrBlank()) "$bakeName • $rawTitle" else rawTitle
        val subtitle = target.alertSubtitle(scheduledAtMs, lang, tr)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!bakeId.isNullOrBlank()) putExtra(EXTRA_BAKE_ID, bakeId)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = Intent(context, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_STEP_ID, target.id)
            putExtra(EXTRA_SCHEDULED_AT, scheduledAtMs)
            if (!bakeId.isNullOrBlank()) putExtra(EXTRA_BAKE_ID, bakeId)
            if (!bakeName.isNullOrBlank()) putExtra(EXTRA_BAKE_NAME, bakeName)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            200 + target.id,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val ackIntent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = ACTION_ACK_STEP
            putExtra(EXTRA_STEP_ID, target.id)
            if (!bakeId.isNullOrBlank()) putExtra(EXTRA_BAKE_ID, bakeId)
        }
        val ackPendingIntent = PendingIntent.getBroadcast(
            context,
            300 + target.id,
            ackIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val silenceIntent = Intent(context, AlarmActionReceiver::class.java).apply {
            action = ACTION_SILENCE_ALARM
            putExtra(EXTRA_STEP_ID, target.id)
            if (!bakeId.isNullOrBlank()) putExtra(EXTRA_BAKE_ID, bakeId)
        }
        val silencePendingIntent = PendingIntent.getBroadcast(
            context,
            400 + target.id,
            silenceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$subtitle\n${tr.notificationBody}"))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "✓ ${tr.ackBtn}", ackPendingIntent)
            .addAction(0, tr.silenceBtn, silencePendingIntent)

        if (audioHandledByService) {
            builder.setSilent(true)
        }

        val notification = builder.build()
        if (!muted && !audioHandledByService) {
            notification.flags = notification.flags or Notification.FLAG_INSISTENT
        }
        return notification
    }

    fun showFallbackNotification(
        context: Context,
        target: BakeAlarmTarget,
        scheduledAtMs: Long,
        lang: AppLanguage,
        muted: Boolean,
        bakeId: String? = null,
        bakeName: String? = null
    ) {
        if (!canPostNotifications(context)) return
        val notification = buildAlarmNotification(
            context = context,
            target = target,
            scheduledAtMs = scheduledAtMs,
            lang = lang,
            muted = muted,
            audioHandledByService = false,
            bakeId = bakeId,
            bakeName = bakeName
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(ALARM_NOTIFICATION_ID, notification)
    }

    fun cancelAlarmNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(ALARM_NOTIFICATION_ID)
    }

    fun updateOngoingBakeNotification(context: Context, summary: OngoingBakeSummary) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val sessionManager = (appContext as? SourdoughApp)?.mediaSessionManager

        if (!summary.isActive || !canPostNotifications(appContext)) {
            sessionManager?.release()
            manager.cancel(ONGOING_BAKE_NOTIFICATION_ID)
            return
        }

        ensureChannels(appContext, summary.lang)
        val tr = Strings.forLang(summary.lang)
        val token = sessionManager?.updateOrRelease(summary)

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showToggleAction = !summary.isRunning || summary.allowNotificationPause
        val mediaStyle = Notification.MediaStyle().apply {
            if (token != null) {
                setMediaSession(token)
            }
            if (showToggleAction) {
                setShowActionsInCompactView(0)
            }
        }

        val builder = Notification.Builder(appContext, ONGOING_BAKE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(summary.title)
            .setContentText(summary.subtitle)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(summary.isRunning)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)
            .setStyle(mediaStyle)

        if (showToggleAction) {
            val toggleIntent = Intent(appContext, AlarmActionReceiver::class.java).apply {
                action = ACTION_TOGGLE_PAUSE_FROM_NOTIF
                putExtra(EXTRA_BAKE_ID, summary.bakeId)
            }
            val togglePendingIntent = PendingIntent.getBroadcast(
                appContext,
                501,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val actionIconRes = if (summary.isRunning) {
                R.drawable.ic_notif_pause
            } else {
                R.drawable.ic_notif_play
            }
            val actionLabel = if (summary.isRunning) tr.notifActionPause else tr.notifActionResume
            val toggleAction = Notification.Action.Builder(
                Icon.createWithResource(appContext, actionIconRes),
                actionLabel,
                togglePendingIntent
            ).build()
            builder.addAction(toggleAction)
        }

        if (summary.usesChronometer) {
            val baseWhen = if (summary.startTimestampMs > 0L) {
                summary.startTimestampMs
            } else {
                System.currentTimeMillis() - summary.elapsedMs.coerceAtLeast(0L)
            }
            builder.setWhen(baseWhen)
            builder.setShowWhen(true)
            builder.setUsesChronometer(true)
        }

        manager.notify(ONGOING_BAKE_NOTIFICATION_ID, builder.build())
    }

    fun showFeedReminderNotification(context: Context, lang: AppLanguage) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return
        ensureChannels(appContext, lang)
        val tr = Strings.forLang(lang)

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            102,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(appContext, AlarmActionReceiver::class.java).apply {
            action = ACTION_DISMISS_FEED_REMINDER
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            appContext,
            601,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, FEED_REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(tr.feedReminderNotifTitle)
            .setContentText(tr.feedReminderNotifBody)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(R.drawable.ic_notification, tr.feedReminderFedAction, dismissPendingIntent)
            .build()

        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(FEED_REMINDER_NOTIFICATION_ID, notification)
    }

    fun cancelFeedReminderNotification(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(FEED_REMINDER_NOTIFICATION_ID)
    }
}
