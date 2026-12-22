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
        val THEME_MODE = stringPreferencesKey("theme_mode")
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
        return mapValuesToState(
            langCode = prefs[Keys.LANG],
            activeTabCode = prefs[Keys.ACTIVE_TAB],
            themeModeCode = prefs[Keys.THEME_MODE],
            scale = prefs[Keys.SCALE],
            checkedIngredients = prefs[Keys.CHECKED_INGREDIENTS],
            statusCode = prefs[Keys.STATUS],
            rawStart = prefs[Keys.START_TIMESTAMP],
            pausedElapsedMs = prefs[Keys.PAUSED_ELAPSED_MS],
            checkedIds = prefs[Keys.CHECKED_IDS],
            triggeredIds = prefs[Keys.TRIGGERED_IDS],
            rawActiveAlert = prefs[Keys.ACTIVE_ALERT_ID],
            muted = prefs[Keys.MUTED],
            feedReminderEnabled = prefs[Keys.FEED_REMINDER_ENABLED],
            feedReminderHour = prefs[Keys.FEED_REMINDER_HOUR],
            feedReminderMinute = prefs[Keys.FEED_REMINDER_MINUTE]
        )
    }

    private fun writeStateToPreferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        state: SourdoughState
    ) {
        prefs[Keys.LANG] = state.lang.code
        prefs[Keys.ACTIVE_TAB] = state.activeTab.code
        prefs[Keys.THEME_MODE] = state.themeMode.code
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

    internal companion object {
        fun mapValuesToState(
            langCode: String? = null,
            activeTabCode: String? = null,
            themeModeCode: String? = null,
            scale: Int? = null,
            checkedIngredients: Set<String>? = null,
            statusCode: String? = null,
            rawStart: Long? = null,
            pausedElapsedMs: Long? = null,
            checkedIds: Set<String>? = null,
            triggeredIds: Set<String>? = null,
            rawActiveAlert: Int? = null,
            muted: Boolean? = null,
            feedReminderEnabled: Boolean? = null,
            feedReminderHour: Int? = null,
            feedReminderMinute: Int? = null
        ): SourdoughState {
            return SourdoughState(
                lang = AppLanguage.fromCode(langCode),
                activeTab = AppTab.fromCode(activeTabCode),
                themeMode = ThemeMode.fromCode(themeModeCode),
                scale = if (scale == 2) 2 else 1,
                checkedIngredients = checkedIngredients ?: emptySet(),
                status = TimerStatus.fromCode(statusCode),
                startTimestamp = if (rawStart != null && rawStart > 0L) rawStart else null,
                pausedElapsedMs = (pausedElapsedMs ?: 0L).coerceAtLeast(0L),
                checkedIds = (checkedIds ?: emptySet())
                    .mapNotNull { it.toIntOrNull() }
                    .toSet(),
                triggeredIds = (triggeredIds ?: emptySet())
                    .mapNotNull { it.toIntOrNull() }
                    .toSet(),
                activeAlertId = if (rawActiveAlert != null && rawActiveAlert > 0) rawActiveAlert else null,
                muted = muted ?: false,
                feedReminderEnabled = feedReminderEnabled ?: true,
                feedReminderHour = (feedReminderHour ?: 9).coerceIn(0, 23),
                feedReminderMinute = (feedReminderMinute ?: 0).coerceIn(0, 59)
            )
        }
    }
}
