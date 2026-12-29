package com.sourdough.timer

import android.app.Application
import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.BakeMediaSessionManager
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.SourdoughDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SourdoughApp : Application() {

    lateinit var dataStore: SourdoughDataStore
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var mediaSessionManager: BakeMediaSessionManager
        private set

    val bakeSyncRepository: BakeSyncRepository by lazy { BakeSyncRepository() }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        dataStore = SourdoughDataStore(this)
        alarmScheduler = AlarmScheduler(this)
        mediaSessionManager = BakeMediaSessionManager(this)
        NotificationHelper.ensureChannels(this, AppLanguage.fromLocale())

        appScope.launch {
            val state = dataStore.getCurrentState()
            NotificationHelper.ensureChannels(this@SourdoughApp, state.lang)
            val nowMs = System.currentTimeMillis()
            if (state.feedReminderEnabled) {
                alarmScheduler.scheduleFeedReminder(state, nowMs)
            } else {
                alarmScheduler.cancelFeedReminder()
            }
            NotificationHelper.updateOngoingBakeNotification(
                this@SourdoughApp,
                buildOngoingBakeSummary(state, nowMs)
            )
        }
    }
}
