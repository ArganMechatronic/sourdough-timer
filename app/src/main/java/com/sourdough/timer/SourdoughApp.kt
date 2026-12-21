package com.sourdough.timer

import android.app.Application
import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.data.SourdoughDataStore

class SourdoughApp : Application() {

    lateinit var dataStore: SourdoughDataStore
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    override fun onCreate() {
        super.onCreate()
        dataStore = SourdoughDataStore(this)
        alarmScheduler = AlarmScheduler(this)
        NotificationHelper.ensureChannels(this)
    }
}
