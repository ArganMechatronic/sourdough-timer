package com.sourdough.timer.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sourdoughDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sourdough_fermentation_prefs"
)

class SourdoughDataStore(private val context: Context) {

    private object Keys {
        val LANG = stringPreferencesKey("lang")
        val ACTIVE_TAB = stringPreferencesKey("active_tab")
        val SCALE = intPreferencesKey("scale")
        val CHECKED_INGREDIENTS = stringSetPreferencesKey("checked_ingredients")
        val STATUS = stringPreferencesKey("status")
        val START_TIMESTAMP = longPreferencesKey("start_timestamp")
        val PAUSED_ELAPSED_MS = longPreferencesKey("paused_elapsed_ms")
        val CHECKED_IDS = stringSetPreferencesKey("checked_ids")
        val TRIGGERED_IDS = stringSetPreferencesKey("triggered_ids")
        val ACTIVE_ALERT_ID = intPreferencesKey("active_alert_id")
        val MUTED = booleanPreferencesKey("muted")
        val FEED_REMINDER_ENABLED = booleanPreferencesKey("feed_reminder_enabled")
        val FEED_REMINDER_HOUR = intPreferencesKey("feed_reminder_hour")
        val FEED_REMINDER_MINUTE = intPreferencesKey("feed_reminder_minute")
    }

    val stateFlow: Flow<SourdoughState> = context.sourdoughDataStore.data.map { prefs ->
        mapPreferencesToState(prefs)
    }

    suspend fun getCurrentState(): SourdoughState = stateFlow.first()

    suspend fun updateState(transform: (SourdoughState) -> SourdoughState): SourdoughState {
        var updated = SourdoughState()
        context.sourdoughDataStore.edit { prefs ->
            val current = mapPreferencesToState(prefs)
            updated = transform(current)
            writeStateToPreferences(prefs, updated)
        }
        return updated
    }

    private fun mapPreferencesToState(prefs: Preferences): SourdoughState {
        val rawStart = prefs[Keys.START_TIMESTAMP]
        val rawActiveAlert = prefs[Keys.ACTIVE_ALERT_ID]
        return SourdoughState(
            lang = AppLanguage.fromCode(prefs[Keys.LANG]),
            activeTab = AppTab.fromCode(prefs[Keys.ACTIVE_TAB]),
            scale = if (prefs[Keys.SCALE] == 2) 2 else 1,
            checkedIngredients = prefs[Keys.CHECKED_INGREDIENTS] ?: emptySet(),
            status = TimerStatus.fromCode(prefs[Keys.STATUS]),
            startTimestamp = if (rawStart != null && rawStart > 0L) rawStart else null,
            pausedElapsedMs = (prefs[Keys.PAUSED_ELAPSED_MS] ?: 0L).coerceAtLeast(0L),
            checkedIds = (prefs[Keys.CHECKED_IDS] ?: emptySet())
                .mapNotNull { it.toIntOrNull() }
                .toSet(),
            triggeredIds = (prefs[Keys.TRIGGERED_IDS] ?: emptySet())
                .mapNotNull { it.toIntOrNull() }
                .toSet(),
            activeAlertId = if (rawActiveAlert != null && rawActiveAlert > 0) rawActiveAlert else null,
            muted = prefs[Keys.MUTED] ?: false,
            feedReminderEnabled = prefs[Keys.FEED_REMINDER_ENABLED] ?: true,
            feedReminderHour = (prefs[Keys.FEED_REMINDER_HOUR] ?: 9).coerceIn(0, 23),
            feedReminderMinute = (prefs[Keys.FEED_REMINDER_MINUTE] ?: 0).coerceIn(0, 59)
        )
    }

    private fun writeStateToPreferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        state: SourdoughState
    ) {
        prefs[Keys.LANG] = state.lang.code
        prefs[Keys.ACTIVE_TAB] = state.activeTab.code
        prefs[Keys.SCALE] = if (state.scale == 2) 2 else 1
        prefs[Keys.CHECKED_INGREDIENTS] = state.checkedIngredients
        prefs[Keys.STATUS] = state.status.code
        if (state.startTimestamp != null) {
            prefs[Keys.START_TIMESTAMP] = state.startTimestamp
        } else {
            prefs.remove(Keys.START_TIMESTAMP)
        }
        prefs[Keys.PAUSED_ELAPSED_MS] = state.pausedElapsedMs.coerceAtLeast(0L)
        prefs[Keys.CHECKED_IDS] = state.checkedIds.map { it.toString() }.toSet()
        prefs[Keys.TRIGGERED_IDS] = state.triggeredIds.map { it.toString() }.toSet()
        if (state.activeAlertId != null) {
            prefs[Keys.ACTIVE_ALERT_ID] = state.activeAlertId
        } else {
            prefs.remove(Keys.ACTIVE_ALERT_ID)
        }
        prefs[Keys.MUTED] = state.muted
        prefs[Keys.FEED_REMINDER_ENABLED] = state.feedReminderEnabled
        prefs[Keys.FEED_REMINDER_HOUR] = state.feedReminderHour.coerceIn(0, 23)
        prefs[Keys.FEED_REMINDER_MINUTE] = state.feedReminderMinute.coerceIn(0, 59)
    }
}
