package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.SourdoughDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FeedReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val appContext = context.applicationContext

        if (action == NotificationHelper.ACTION_DISMISS_FEED_REMINDER) {
            NotificationHelper.cancelFeedReminderNotification(appContext)
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = SourdoughDataStore(appContext)
                val state = dataStore.getCurrentState()
                val scheduler = AlarmScheduler(appContext)
                if (state.feedReminderEnabled) {
                    NotificationHelper.showFeedReminderNotification(appContext, state.lang)
                    scheduler.scheduleFeedReminder(state, System.currentTimeMillis())
                } else {
                    scheduler.cancelFeedReminder()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
