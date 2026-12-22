package com.sourdough.timer.alarm

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sourdough.timer.R
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.AlarmActivity
import com.sourdough.timer.ui.MainActivity

object NotificationHelper {
    const val ALARM_CHANNEL_ID = "sourdough_alarm_channel_v1"
    const val SILENT_ALARM_CHANNEL_ID = "sourdough_silent_alarm_channel_v1"
    const val ONGOING_BAKE_CHANNEL_ID = "sourdough_ongoing_bake_v2"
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
            NotificationManager.IMPORTANCE_DEFAULT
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
        sessionManager?.release()
        val tr = Strings.forLang(summary.lang)

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (summary.bakeId.isNotBlank()) {
                putExtra(EXTRA_BAKE_ID, summary.bakeId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            appContext,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val collapsedViews = RemoteViews(appContext.packageName, R.layout.notification_ongoing_timer)
        val expandedViews = RemoteViews(appContext.packageName, R.layout.notification_ongoing_timer_expanded)

        val headerTitle = if (summary.bakeName.isNotBlank() && summary.stageName.isNotBlank()) {
            "${summary.bakeName} • ${summary.stageName}"
        } else {
            summary.title
        }
        collapsedViews.setTextViewText(R.id.notif_title, headerTitle)
        collapsedViews.setTextViewText(R.id.notif_subtitle, summary.subtitle)

        val badgeText = if (summary.title.contains("+")) {
            summary.title
        } else {
            summary.bakeName.ifBlank { summary.title }
        }
        expandedViews.setTextViewText(R.id.notif_bake_badge, badgeText)
        if (summary.stageName.isNotBlank()) {
            expandedViews.setTextViewText(R.id.notif_stage_name, summary.stageName)
            expandedViews.setViewVisibility(R.id.notif_stage_name, View.VISIBLE)
        } else {
            expandedViews.setViewVisibility(R.id.notif_stage_name, View.GONE)
        }
        expandedViews.setTextViewText(R.id.notif_subtitle, summary.subtitle)

        val isUntimedManual = !summary.isRunning &&
            !summary.isCountdown &&
            !summary.usesChronometer &&
            summary.totalMs == 0L

        fun applyTimerViews(views: RemoteViews) {
            if (isUntimedManual) {
                views.setViewVisibility(R.id.notif_chronometer, View.GONE)
                views.setViewVisibility(R.id.notif_static_timer, View.GONE)
            } else if (summary.isRunning) {
                val baseRealtime = if (summary.isCountdown) {
                    SystemClock.elapsedRealtime() + summary.timerDisplayMs.coerceAtLeast(0L)
                } else {
                    SystemClock.elapsedRealtime() - summary.timerDisplayMs.coerceAtLeast(0L)
                }
                views.setChronometerCountDown(R.id.notif_chronometer, summary.isCountdown)
                views.setChronometer(R.id.notif_chronometer, baseRealtime, null, true)
                views.setViewVisibility(R.id.notif_chronometer, View.VISIBLE)
                views.setViewVisibility(R.id.notif_static_timer, View.GONE)
            } else {
                val formatted = if (summary.usesChronometer) {
                    TimeFormatting.formatHMS(summary.timerDisplayMs)
                } else {
                    TimeFormatting.formatMMSS(summary.timerDisplayMs)
                }
                views.setTextViewText(R.id.notif_static_timer, formatted)
                views.setViewVisibility(R.id.notif_chronometer, View.GONE)
                views.setViewVisibility(R.id.notif_static_timer, View.VISIBLE)
            }
        }

        applyTimerViews(collapsedViews)
        applyTimerViews(expandedViews)

        if (!isUntimedManual && summary.totalMs > 0L) {
            val progress = ((summary.elapsedMs.toDouble() / summary.totalMs.toDouble()) * 1000.0)
                .toInt()
                .coerceIn(0, 1000)
            expandedViews.setViewVisibility(R.id.notif_progress, View.VISIBLE)
            expandedViews.setProgressBar(R.id.notif_progress, 1000, progress, false)
        } else {
            expandedViews.setViewVisibility(R.id.notif_progress, View.GONE)
        }

        val showToggleAction = !summary.isRunning || summary.allowNotificationPause

        val builder = NotificationCompat.Builder(appContext, ONGOING_BAKE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(summary.title)
            .setContentText(summary.subtitle)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(summary.isRunning)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPendingIntent)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(collapsedViews)
            .setCustomBigContentView(expandedViews)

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
            builder.addAction(actionIconRes, actionLabel, togglePendingIntent)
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
