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
        val rawFridgeStart = prefs[Keys.FRIDGE_START_TIMESTAMP]
        val rawActiveAlert = prefs[Keys.ACTIVE_ALERT_ID]
        val (flourGrams, loafCount) = resolveFlourAndLoaves(
            rawFlourGrams = prefs[Keys.FLOUR_GRAMS],
            rawLegacyScale = prefs[Keys.SCALE],
            rawLoafCount = prefs[Keys.LOAF_COUNT]
        )
        return SourdoughState(
            lang = AppLanguage.fromCode(prefs[Keys.LANG]),
            activeTab = AppTab.fromCode(prefs[Keys.ACTIVE_TAB]),
            scale = if (loafCount >= 2) 2 else 1,
            flourGrams = flourGrams,
            loafCount = loafCount,
            bakeStage = BakeStage.fromCode(prefs[Keys.BAKE_STAGE]),
            ovenPhase = OvenPhase.fromCode(prefs[Keys.OVEN_PHASE]),
            fridgeStartTimestamp = if (rawFridgeStart != null && rawFridgeStart > 0L) rawFridgeStart else null,
            accumulatedPrepMs = (prefs[Keys.ACCUMULATED_PREP_MS] ?: 0L).coerceAtLeast(0L),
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
            muted = prefs[Keys.MUTED] ?: false
        )
    }

    private fun writeStateToPreferences(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        state: SourdoughState
    ) {
        val clampedFlour = ScalingCalculator.clampFlourGrams(state.flourGrams)
        val clampedLoaves = ScalingCalculator.clampLoafCount(state.loafCount)
        prefs[Keys.LANG] = state.lang.code
        prefs[Keys.ACTIVE_TAB] = state.activeTab.code
        prefs[Keys.SCALE] = if (clampedLoaves >= 2) 2 else 1
        prefs[Keys.FLOUR_GRAMS] = clampedFlour
        prefs[Keys.LOAF_COUNT] = clampedLoaves
        prefs[Keys.BAKE_STAGE] = state.bakeStage.code
        prefs[Keys.OVEN_PHASE] = state.ovenPhase.code
        if (state.fridgeStartTimestamp != null) {
            prefs[Keys.FRIDGE_START_TIMESTAMP] = state.fridgeStartTimestamp
        } else {
            prefs.remove(Keys.FRIDGE_START_TIMESTAMP)
        }
        prefs[Keys.ACCUMULATED_PREP_MS] = state.accumulatedPrepMs.coerceAtLeast(0L)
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
    }

    companion object {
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
