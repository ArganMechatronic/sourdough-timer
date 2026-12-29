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
import java.util.Locale

private val Context.sourdoughDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sourdough_fermentation_prefs"
)

class SourdoughDataStore(private val context: Context) {

    private object Keys {
        val LANG = stringPreferencesKey("lang")
        val ACTIVE_TAB = stringPreferencesKey("active_tab")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val CHRISTMAS_MODE = booleanPreferencesKey("christmas_mode")
        val SCALE = intPreferencesKey("scale")
        val FLOUR_GRAMS = intPreferencesKey("flour_grams")
        val LOAF_COUNT = intPreferencesKey("loaf_count")
        val BAKE_STAGE = stringPreferencesKey("bake_stage")
        val OVEN_PHASE = stringPreferencesKey("oven_phase")
        val FRIDGE_START_TIMESTAMP = longPreferencesKey("fridge_start_timestamp")
        val ACCUMULATED_PREP_MS = longPreferencesKey("accumulated_prep_ms")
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
        val BAKES_ENCODED = stringPreferencesKey("bakes_encoded")
        val BAKE_EXTRAS_ENCODED = stringPreferencesKey("bake_extras_encoded")
        val ACTIVE_BAKE_ID = stringPreferencesKey("active_bake_id")
        val ALARM_RINGTONE_URI = stringPreferencesKey("alarm_ringtone_uri")
        val ALARM_RINGTONE_TITLE = stringPreferencesKey("alarm_ringtone_title")
        val SERVER_BASE_URL = stringPreferencesKey("server_base_url")
        val AUTH_TOKEN = stringPreferencesKey("auth_token")
        val AUTH_USER_JSON = stringPreferencesKey("auth_user_json")
        val FAMILY_INFO_JSON = stringPreferencesKey("family_info_json")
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

    suspend fun updateBakeExtras(
        bakeId: String,
        transform: (BakeSession) -> BakeSession
    ): SourdoughState = updateState { state -> state.updateBake(bakeId, transform) }

    private fun mapPreferencesToState(prefs: Preferences): SourdoughState {
        return mapValuesToState(
            langCode = prefs[Keys.LANG],
            activeTabCode = prefs[Keys.ACTIVE_TAB],
            themeModeCode = prefs[Keys.THEME_MODE],
            christmasMode = prefs[Keys.CHRISTMAS_MODE],
            scale = prefs[Keys.SCALE],
            flourGrams = prefs[Keys.FLOUR_GRAMS],
            loafCount = prefs[Keys.LOAF_COUNT],
            bakeStageCode = prefs[Keys.BAKE_STAGE],
            ovenPhaseCode = prefs[Keys.OVEN_PHASE],
            rawFridgeStart = prefs[Keys.FRIDGE_START_TIMESTAMP],
            accumulatedPrepMs = prefs[Keys.ACCUMULATED_PREP_MS],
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
            feedReminderMinute = prefs[Keys.FEED_REMINDER_MINUTE],
            bakesEncoded = prefs[Keys.BAKES_ENCODED],
            bakeExtrasEncoded = prefs[Keys.BAKE_EXTRAS_ENCODED],
            activeBakeId = prefs[Keys.ACTIVE_BAKE_ID],
            alarmRingtoneUri = prefs[Keys.ALARM_RINGTONE_URI],
            alarmRingtoneTitle = prefs[Keys.ALARM_RINGTONE_TITLE],
            serverBaseUrl = prefs[Keys.SERVER_BASE_URL],
            authToken = prefs[Keys.AUTH_TOKEN],
            authUserJson = prefs[Keys.AUTH_USER_JSON],
            familyInfoJson = prefs[Keys.FAMILY_INFO_JSON],
            defaultLocale = Locale.getDefault()
        )
    }

    private fun writeStateToPreferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        state: SourdoughState
    ) {
        val active = state.activeBake
        val clampedFlour = ScalingCalculator.clampFlourGrams(active.flourGrams)
        val clampedLoaves = ScalingCalculator.clampLoafCount(active.loafCount)
        prefs[Keys.LANG] = state.lang.code
        prefs[Keys.ACTIVE_TAB] = state.activeTab.code
        prefs[Keys.THEME_MODE] = state.themeMode.code
        prefs[Keys.CHRISTMAS_MODE] = state.christmasMode
        // Mirror active bake into legacy single-bake keys for clean rollback/readability
        prefs[Keys.SCALE] = if (clampedLoaves >= 2) 2 else 1
        prefs[Keys.FLOUR_GRAMS] = clampedFlour
        prefs[Keys.LOAF_COUNT] = clampedLoaves
        prefs[Keys.BAKE_STAGE] = active.bakeStage.code
        prefs[Keys.OVEN_PHASE] = active.ovenPhase.code
        if (active.fridgeStartTimestamp != null) {
            prefs[Keys.FRIDGE_START_TIMESTAMP] = active.fridgeStartTimestamp
        } else {
            prefs.remove(Keys.FRIDGE_START_TIMESTAMP)
        }
        prefs[Keys.ACCUMULATED_PREP_MS] = active.accumulatedPrepMs.coerceAtLeast(0L)
        prefs[Keys.CHECKED_INGREDIENTS] = active.checkedIngredients
        prefs[Keys.STATUS] = active.status.code
        if (active.startTimestamp != null) {
            prefs[Keys.START_TIMESTAMP] = active.startTimestamp
        } else {
            prefs.remove(Keys.START_TIMESTAMP)
        }
        prefs[Keys.PAUSED_ELAPSED_MS] = active.pausedElapsedMs.coerceAtLeast(0L)
        prefs[Keys.CHECKED_IDS] = active.checkedIds.map { it.toString() }.toSet()
        prefs[Keys.TRIGGERED_IDS] = active.triggeredIds.map { it.toString() }.toSet()
        if (active.activeAlertId != null) {
            prefs[Keys.ACTIVE_ALERT_ID] = active.activeAlertId
        } else {
            prefs.remove(Keys.ACTIVE_ALERT_ID)
        }
        prefs[Keys.MUTED] = state.muted
        prefs[Keys.FEED_REMINDER_ENABLED] = state.feedReminderEnabled
        prefs[Keys.FEED_REMINDER_HOUR] = state.feedReminderHour.coerceIn(0, 23)
        prefs[Keys.FEED_REMINDER_MINUTE] = state.feedReminderMinute.coerceIn(0, 59)
        prefs[Keys.BAKES_ENCODED] = BakeSessionCodec.encode(state.safeBakes)
        prefs[Keys.BAKE_EXTRAS_ENCODED] = BakeExtrasCodec.encode(state.safeBakes)
        prefs[Keys.ACTIVE_BAKE_ID] = active.id
        if (!state.alarmRingtoneUri.isNullOrBlank()) {
            prefs[Keys.ALARM_RINGTONE_URI] = state.alarmRingtoneUri
        } else {
            prefs.remove(Keys.ALARM_RINGTONE_URI)
        }
        if (!state.alarmRingtoneTitle.isNullOrBlank()) {
            prefs[Keys.ALARM_RINGTONE_TITLE] = state.alarmRingtoneTitle
        } else {
            prefs.remove(Keys.ALARM_RINGTONE_TITLE)
        }
        prefs[Keys.SERVER_BASE_URL] = BakeSyncFormatter.normalizeBaseUrl(state.serverBaseUrl)
        if (!state.authToken.isNullOrBlank()) {
            prefs[Keys.AUTH_TOKEN] = state.authToken
        } else {
            prefs.remove(Keys.AUTH_TOKEN)
        }
        if (state.authUser != null) {
            prefs[Keys.AUTH_USER_JSON] = BakeJsonCodec.serializeAuthUserProfile(state.authUser)
        } else {
            prefs.remove(Keys.AUTH_USER_JSON)
        }
        if (state.familyState != null) {
            prefs[Keys.FAMILY_INFO_JSON] = BakeJsonCodec.serializeFamilyInfo(state.familyState)
        } else {
            prefs.remove(Keys.FAMILY_INFO_JSON)
        }
    }

    internal companion object {
        fun mapValuesToState(
            langCode: String? = null,
            activeTabCode: String? = null,
            themeModeCode: String? = null,
            christmasMode: Boolean? = null,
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
            feedReminderMinute: Int? = null,
            flourGrams: Int? = null,
            loafCount: Int? = null,
            bakeStageCode: String? = null,
            ovenPhaseCode: String? = null,
            rawFridgeStart: Long? = null,
            accumulatedPrepMs: Long? = null,
            bakesEncoded: String? = null,
            activeBakeId: String? = null,
            alarmRingtoneUri: String? = null,
            alarmRingtoneTitle: String? = null,
            serverBaseUrl: String? = null,
            bakeExtrasEncoded: String? = null,
            authToken: String? = null,
            authUserJson: String? = null,
            familyInfoJson: String? = null,
            defaultLocale: Locale = Locale.getDefault()
        ): SourdoughState {
            val decodedBakes = BakeSessionCodec.decode(bakesEncoded)
            val baseBakes = if (decodedBakes.isNotEmpty()) {
                decodedBakes
            } else {
                val (resolvedFlour, resolvedLoaves) = resolveFlourAndLoaves(
                    rawFlourGrams = flourGrams,
                    rawLegacyScale = scale,
                    rawLoafCount = loafCount
                )
                listOf(
                    BakeSession(
                        id = BakeSession.DEFAULT_BAKE_ID,
                        slot = 0,
                        flourGrams = resolvedFlour,
                        loafCount = resolvedLoaves,
                        bakeStage = BakeStage.fromCode(bakeStageCode),
                        ovenPhase = OvenPhase.fromCode(ovenPhaseCode),
                        fridgeStartTimestamp = if (rawFridgeStart != null && rawFridgeStart > 0L) rawFridgeStart else null,
                        accumulatedPrepMs = (accumulatedPrepMs ?: 0L).coerceAtLeast(0L),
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
                        activeAlertId = if (rawActiveAlert != null && rawActiveAlert > 0) rawActiveAlert else null
                    )
                )
            }
            val resolvedBakes = BakeExtrasCodec.hydrate(baseBakes, bakeExtrasEncoded)
            val resolvedActiveId = if (activeBakeId != null && resolvedBakes.any { it.id == activeBakeId }) {
                activeBakeId
            } else {
                resolvedBakes.first().id
            }

            val resolvedAuthUser = authUserJson?.takeIf { it.isNotBlank() }?.let { raw ->
                try {
                    BakeJsonCodec.parseAuthUserProfile(raw)
                } catch (_: Exception) {
                    null
                }
            }
            val resolvedFamily = familyInfoJson?.takeIf { it.isNotBlank() }?.let { raw ->
                try {
                    BakeJsonCodec.parseFamilyInfo(raw)
                } catch (_: Exception) {
                    null
                }
            }

            return SourdoughState(
                lang = if (langCode.isNullOrBlank()) {
                    AppLanguage.fromLocale(defaultLocale)
                } else {
                    AppLanguage.fromCode(langCode)
                },
                activeTab = AppTab.fromCode(activeTabCode),
                themeMode = ThemeMode.fromCode(themeModeCode),
                christmasMode = christmasMode ?: false,
                muted = muted ?: false,
                feedReminderEnabled = feedReminderEnabled ?: true,
                feedReminderHour = (feedReminderHour ?: 9).coerceIn(0, 23),
                feedReminderMinute = (feedReminderMinute ?: 0).coerceIn(0, 59),
                alarmRingtoneUri = alarmRingtoneUri?.takeIf { it.isNotBlank() },
                alarmRingtoneTitle = alarmRingtoneTitle?.takeIf { it.isNotBlank() },
                serverBaseUrl = BakeSyncFormatter.normalizeBaseUrl(
                    serverBaseUrl ?: DEFAULT_SERVER_BASE_URL
                ),
                bakes = resolvedBakes,
                activeBakeId = resolvedActiveId,
                authToken = authToken?.takeIf { it.isNotBlank() },
                authUser = resolvedAuthUser,
                familyState = resolvedFamily
            )
        }

        fun resolveFlourAndLoaves(
            rawFlourGrams: Int?,
            rawLegacyScale: Int?,
            rawLoafCount: Int?
        ): Pair<Int, Int> {
            if (rawFlourGrams != null) {
                return ScalingCalculator.clampFlourGrams(rawFlourGrams) to
                    ScalingCalculator.clampLoafCount(rawLoafCount ?: ScalingCalculator.DEFAULT_LOAF_COUNT)
            }
            if (rawLegacyScale != null) {
                val legacyScale = if (rawLegacyScale == 2) 2 else 1
                return (500 * legacyScale) to legacyScale
            }
            return ScalingCalculator.DEFAULT_FLOUR_GRAMS to
                ScalingCalculator.clampLoafCount(rawLoafCount ?: ScalingCalculator.DEFAULT_LOAF_COUNT)
        }
    }
}
