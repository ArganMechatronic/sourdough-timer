package com.sourdough.timer.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sourdough.timer.data.SourdoughDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val targetId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)

        AlarmPlaybackService.stop(context.applicationContext)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dataStore = SourdoughDataStore(context.applicationContext)
                when (action) {
                    NotificationHelper.ACTION_ACK_STEP -> {
                        dataStore.updateState { state ->
                            val newChecked = if (targetId > 0) state.checkedIds + targetId else state.checkedIds
                            state.copy(
                                checkedIds = newChecked,
                                activeAlertId = null
                            )
                        }
                    }
                    NotificationHelper.ACTION_SILENCE_ALARM -> {
                        dataStore.updateState { state ->
                            state.copy(activeAlertId = null)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
