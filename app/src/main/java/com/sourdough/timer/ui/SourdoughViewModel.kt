package com.sourdough.timer.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sourdough.timer.BuildConfig
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AmbientTempResult
import com.sourdough.timer.data.AmbientTemperatureRepository
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.AuthSessionResponse
import com.sourdough.timer.data.BULK_FOLD_COUNT
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeStatsResponse
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.BakeWorkflowTransitions
import com.sourdough.timer.data.FamilyBakeActionRequest
import com.sourdough.timer.data.FamilyBakesResponse
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.IngredientSkus
import com.sourdough.timer.data.LeaderboardResponse
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.PersistedBakeRecord
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SeedAddition
import com.sourdough.timer.data.SeedType
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TempSample
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.UserStatsResponse
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.i18n.Strings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

sealed interface ServerHealthUiState {
    data object Idle : ServerHealthUiState
    data object Checking : ServerHealthUiState
    data class Connected(val schemaVersion: Int) : ServerHealthUiState
    data class Offline(val message: String) : ServerHealthUiState
}

sealed interface StatsUiState {
    data object Idle : StatsUiState
    data object Loading : StatsUiState
    data class Loaded(val stats: BakeStatsResponse) : StatsUiState
    data class Error(val message: String, val isOffline: Boolean = false) : StatsUiState
}

sealed interface LeaderboardUiState {
    data object Idle : LeaderboardUiState
    data object Loading : LeaderboardUiState
    data class Loaded(val data: LeaderboardResponse) : LeaderboardUiState
    data class Error(val message: String) : LeaderboardUiState
}

sealed interface InspectedUserStatsUiState {
    data object Idle : InspectedUserStatsUiState
    data object Loading : InspectedUserStatsUiState
    data class Loaded(val data: UserStatsResponse) : InspectedUserStatsUiState
    data class Error(val message: String, val isPrivate: Boolean = false) : InspectedUserStatsUiState
}

sealed interface FamilyBakesUiState {
    data object Idle : FamilyBakesUiState
    data object Loading : FamilyBakesUiState
    data class Loaded(val data: FamilyBakesResponse) : FamilyBakesUiState
    data class Error(val message: String) : FamilyBakesUiState
}

internal data class PhotoSyncOutcome(
    val photoSynced: Boolean,
    val syncStatus: BakeSyncStatus,
    val lastSyncError: String?,
    val syncedVersion: Int? = null
)

internal object BakeSessionTransitions {

    fun toBulkFermentation(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.PREPARATION) return bake
        val autolyseElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
        val autolyseMin = (autolyseElapsed / 60_000L).toInt().coerceAtLeast(0)
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + autolyseElapsed,
            autolyseActualMinutes = autolyseMin,
            bakeStage = BakeStage.BULK_FERMENTATION,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null
        )
    }

    fun toFirstShaping(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.BULK_FERMENTATION) return bake
        val stageElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
        val completedFolds = bake.checkedIds.count { it in 1..BULK_FOLD_COUNT }
        val bulkMin = (stageElapsed / 60_000L).toInt().coerceAtLeast(0)
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + stageElapsed,
            completedFoldCount = completedFolds,
            bulkActualMinutes = bulkMin,
            bakeStage = BakeStage.FIRST_SHAPING,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null
        )
    }

    fun toColdProof(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.FIRST_SHAPING) return bake
        val stageElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + stageElapsed,
            bakeStage = BakeStage.COLD_PROOF,
            fridgeStartTimestamp = null,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null
        )
    }

    fun toBaking(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.COLD_PROOF) return bake
        val fridgeElapsed = bake.fridgeElapsedMs(nowMs)
        val coldProofMin = (fridgeElapsed / 60_000L).toInt().coerceAtLeast(0)
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + fridgeElapsed,
            coldProofActualMinutes = coldProofMin,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            fridgeStartTimestamp = null,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null
        )
    }

    /**
     * Splits 1 loaf out of a multi-loaf batch in [BakeStage.COLD_PROOF] into a dedicated
     * [BakeStage.BAKING] session with canonical parent/batch UUID lineage.
     */
    fun splitOneLoafToBaking(
        state: SourdoughState,
        bakeId: String,
        nowMs: Long
    ): SourdoughState? = BakeWorkflowTransitions.splitOneLoafToBaking(state, bakeId, nowMs)

    fun toCooling(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.BAKING) return bake
        val bakeElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
        val bakeMin = (bakeElapsed / 60_000L).toInt().coerceAtLeast(0)
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + bakeElapsed,
            bakeActualMinutes = bakeMin,
            bakeStage = BakeStage.COMPLETED,
            status = TimerStatus.RUNNING,
            startTimestamp = nowMs,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null
        )
    }

    fun toFinished(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.BAKING && bake.bakeStage != BakeStage.COMPLETED) {
            return bake
        }
        val stageElapsed = if (bake.bakeStage == BakeStage.BAKING) {
            bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
        } else {
            0L
        }
        val bakeMin = if (bake.bakeStage == BakeStage.BAKING) {
            (stageElapsed / 60_000L).toInt().coerceAtLeast(0)
        } else {
            bake.bakeActualMinutes
        }
        val coolingMin = if (bake.bakeStage == BakeStage.COMPLETED) {
            val coolingElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs(nowMs))
            (coolingElapsed / 60_000L).toInt().coerceAtLeast(0)
        } else {
            bake.coolingActualMinutes
        }
        return bake.copy(
            accumulatedPrepMs = bake.accumulatedPrepMs + stageElapsed,
            bakeActualMinutes = bakeMin,
            coolingActualMinutes = coolingMin,
            bakeStage = BakeStage.COMPLETED,
            status = TimerStatus.FINISHED,
            startTimestamp = null,
            pausedElapsedMs = bake.currentStageDurationMs(nowMs),
            activeAlertId = null
        )
    }

    fun selectFlourMixPreset(bake: BakeSession, preset: FlourMixPreset): BakeSession {
        if (bake.isScalingLocked()) return bake
        return bake.copy(flourMix = preset.toConfig())
    }

    fun adjustFlourPct(bake: BakeSession, target: FlourAdjustTarget, deltaPct: Int): BakeSession {
        if (bake.isScalingLocked()) return bake
        return bake.copy(flourMix = bake.flourMix.adjustFlourPct(target, deltaPct))
    }

    fun adjustSeedPct(bake: BakeSession, seedType: SeedType, deltaPct: Int): BakeSession {
        if (bake.isScalingLocked()) return bake
        return bake.copy(flourMix = bake.flourMix.adjustSeedPct(seedType.sku, deltaPct))
    }

    fun adjustHydrationPct(bake: BakeSession, deltaPct: Double): BakeSession {
        if (bake.isScalingLocked()) return bake
        return bake.copy(flourMix = bake.flourMix.adjustHydration(deltaPct))
    }

    /**
     * Adjusts an oven phase duration by [deltaMin] (e.g. -1 or +1 min).
     * Works both before starting (`IDLE`) and live during baking (`RUNNING` / `PAUSED`),
     * preventing a running phase from shrinking below `elapsedInPhase + 1 min`.
     */
    fun adjustOvenPhaseMinutes(
        bake: BakeSession,
        phase: OvenPhase,
        deltaMin: Int,
        nowMs: Long
    ): BakeSession {
        if (bake.bakeStage != BakeStage.BAKING || bake.status == TimerStatus.FINISHED || deltaMin == 0) {
            return bake
        }
        val baseTimings = ScalingCalculator.timings(
            flourGrams = bake.flourGrams,
            loafCount = bake.loafCount,
            ambientTempC = bake.ambientTempC,
            flourMix = bake.flourMix
        )
        val currentTimings = bake.currentTimings(nowMs)
        val currentMinutes = currentTimings.ovenDurationMinutes(phase)
        val baseMinutes = baseTimings.ovenDurationMinutes(phase)

        var minAllowed = ScalingCalculator.MIN_OVEN_PHASE_MINUTES
        if (bake.status == TimerStatus.RUNNING || bake.status == TimerStatus.PAUSED) {
            val elapsedMs = bake.currentStageElapsedMs(nowMs)
            val phaseStartMs = currentTimings.ovenPhaseStartOffsetMs(phase)
            if (elapsedMs >= phaseStartMs) {
                val elapsedInPhaseMs = (elapsedMs - phaseStartMs).coerceAtLeast(0L)
                val minForRemaining = ((elapsedInPhaseMs / 60_000L).toInt() + 1)
                    .coerceAtLeast(ScalingCalculator.MIN_OVEN_PHASE_MINUTES)
                minAllowed = maxOf(minAllowed, minForRemaining)
            }
        }

        val targetMinutes = (currentMinutes + deltaMin)
            .coerceIn(minAllowed, ScalingCalculator.MAX_OVEN_PHASE_MINUTES)
        if (targetMinutes == currentMinutes) return bake

        val newDelta = targetMinutes - baseMinutes
        return when (phase) {
            OvenPhase.CLOSED -> bake.copy(ovenClosedDeltaMin = newDelta)
            OvenPhase.OPEN -> bake.copy(ovenOpenDeltaMin = newDelta)
            OvenPhase.UPSIDE_DOWN -> bake.copy(ovenUpsideDownDeltaMin = newDelta)
        }
    }

    /**
     * Merges unfinished/in-progress bakes fetched from `sourdough-server` into local state,
     * deduplicating by `serverUuid` and replacing a lone blank idle placeholder bake.
     * Returns `(updatedState, restoredCount)`.
     */
    fun restoreActiveBakesFromServer(
        state: SourdoughState,
        remoteBakes: List<PersistedBakeRecord>,
        nowMs: Long
    ): Pair<SourdoughState, Int> {
        val unfinished = remoteBakes.filter { rec ->
            val stage = BakeStage.fromCode(rec.bakeStage)
            val status = TimerStatus.fromCode(rec.timerStatus)
            stage != BakeStage.COMPLETED &&
                (stage != BakeStage.PREPARATION || status != TimerStatus.IDLE)
        }
        if (unfinished.isEmpty()) return state to 0

        val existingList = state.safeBakes
        val existingUuids = existingList.mapNotNull { it.serverUuid.takeIf(String::isNotBlank) }.toSet()
        val toImport = unfinished.filter { it.bakeUuid.isNotBlank() && it.bakeUuid !in existingUuids }
        if (toImport.isEmpty()) return state to 0

        val isSinglePristineBlank = existingList.size == 1 && existingList.first().let { b ->
            b.bakeStage == BakeStage.PREPARATION &&
                b.status == TimerStatus.IDLE &&
                b.checkedIngredients.isEmpty() &&
                b.checkedIds.isEmpty() &&
                b.name.isBlank() &&
                b.accumulatedPrepMs == 0L
        }

        val working = if (isSinglePristineBlank) mutableListOf<BakeSession>() else existingList.toMutableList()
        var restoredCount = 0
        var firstRestoredId: String? = null

        for (rec in toImport) {
            if (working.size >= BakeSession.MAX_CONCURRENT_BAKES) break
            val slot = BakeSession.allocateNextSlot(working)
            val session = persistedRecordToBakeSession(rec, slot, nowMs)
            working += session
            if (firstRestoredId == null) firstRestoredId = session.id
            restoredCount++
        }

        if (restoredCount == 0) return state to 0
        return state.copy(
            bakes = working,
            activeBakeId = firstRestoredId ?: state.activeBakeId
        ) to restoredCount
    }

    fun persistedRecordToBakeSession(
        rec: PersistedBakeRecord,
        slot: Int,
        nowMs: Long
    ): BakeSession {
        val stage = BakeStage.fromCode(rec.bakeStage)
        val status = TimerStatus.fromCode(rec.timerStatus)
        val ovenPhase = OvenPhase.fromCode(rec.ovenPhase)
        val flourMix = reconstructFlourMix(rec)

        return BakeSession(
            id = "bake-${rec.bakeUuid}",
            slot = slot,
            name = rec.breadCooked.trim(),
            createdAtMs = nowMs,
            flourGrams = ScalingCalculator.clampFlourGrams(rec.flourGrams),
            loafCount = ScalingCalculator.clampLoafCount(rec.loafCount),
            bakeStage = stage,
            ovenPhase = ovenPhase,
            fridgeStartTimestamp = rec.fridgeStartMs,
            accumulatedPrepMs = rec.accumulatedPrepMs.coerceAtLeast(0L),
            checkedIngredients = rec.checkedIngredients.toSet(),
            status = status,
            startTimestamp = rec.stageStartMs ?: rec.fridgeStartMs,
            pausedElapsedMs = rec.pausedElapsedMs.coerceAtLeast(0L),
            checkedIds = rec.checkedSteps.toSet(),
            triggeredIds = emptySet(),
            activeAlertId = null,
            serverUuid = rec.bakeUuid,
            syncStatus = BakeSyncStatus.SYNCED,
            lastSyncError = null,
            flourMix = flourMix,
            localPhotoPath = null,
            photoSynced = rec.photoCount > 0,
            completedFoldCount = rec.completedFoldCount.coerceAtLeast(0),
            autolyseActualMinutes = rec.autolyseMinutes.coerceAtLeast(0),
            bulkActualMinutes = rec.bulkMinutes.coerceAtLeast(0),
            coldProofActualMinutes = rec.coldProofMinutes.coerceAtLeast(0),
            bakeActualMinutes = rec.bakeMinutes.coerceAtLeast(0),
            coolingActualMinutes = rec.coolingMinutes.coerceAtLeast(0),
            ambientTempC = ScalingCalculator.clampAmbientTempC(
                rec.ambientTempC ?: ScalingCalculator.DEFAULT_AMBIENT_TEMP_C
            ),
            ovenClosedDeltaMin = rec.ovenClosedDeltaMin,
            ovenOpenDeltaMin = rec.ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin = rec.ovenUpsideDownDeltaMin,
            parentBakeUuid = rec.parentBakeUuid,
            batchUuid = rec.batchUuid,
            version = rec.version.coerceAtLeast(1),
            shareWithFamily = rec.shareWithFamily,
            lastUpdatedByName = rec.lastUpdatedByName,
            tempSamples = rec.tempSamples,
            forecastPoints = rec.forecastPoints
        )
    }

    /**
     * Applies a remote family/server update onto a local [BakeSession] only when
     * `remote.version > local.version` (or [force] is true on conflict resolution).
     */
    fun mergeRemoteBakeSession(
        local: BakeSession,
        remote: PersistedBakeRecord,
        force: Boolean = false
    ): BakeSession {
        if (!force && remote.version <= local.version) return local
        val stage = BakeStage.fromCode(remote.bakeStage)
        val status = TimerStatus.fromCode(remote.timerStatus)
        val ovenPhase = OvenPhase.fromCode(remote.ovenPhase)
        val flourMix = reconstructFlourMix(remote)
        val newChecked = remote.checkedSteps.toSet()
        val clearAlert = local.activeAlertId != null &&
            (local.bakeStage != stage || local.activeAlertId in newChecked)

        return local.copy(
            name = remote.breadCooked.trim(),
            flourGrams = ScalingCalculator.clampFlourGrams(remote.flourGrams),
            loafCount = ScalingCalculator.clampLoafCount(remote.loafCount),
            bakeStage = stage,
            ovenPhase = ovenPhase,
            fridgeStartTimestamp = remote.fridgeStartMs,
            accumulatedPrepMs = remote.accumulatedPrepMs.coerceAtLeast(0L),
            checkedIngredients = remote.checkedIngredients.toSet(),
            status = status,
            startTimestamp = remote.stageStartMs ?: remote.fridgeStartMs,
            pausedElapsedMs = remote.pausedElapsedMs.coerceAtLeast(0L),
            checkedIds = newChecked,
            activeAlertId = if (clearAlert) null else local.activeAlertId,
            serverUuid = remote.bakeUuid,
            syncStatus = BakeSyncStatus.SYNCED,
            lastSyncError = null,
            flourMix = flourMix,
            photoSynced = local.photoSynced || remote.photoCount > 0,
            completedFoldCount = remote.completedFoldCount.coerceAtLeast(0),
            autolyseActualMinutes = remote.autolyseMinutes.coerceAtLeast(0),
            bulkActualMinutes = remote.bulkMinutes.coerceAtLeast(0),
            coldProofActualMinutes = remote.coldProofMinutes.coerceAtLeast(0),
            bakeActualMinutes = remote.bakeMinutes.coerceAtLeast(0),
            coolingActualMinutes = remote.coolingMinutes.coerceAtLeast(0),
            ambientTempC = ScalingCalculator.clampAmbientTempC(
                remote.ambientTempC ?: local.ambientTempC
            ),
            ovenClosedDeltaMin = remote.ovenClosedDeltaMin,
            ovenOpenDeltaMin = remote.ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin = remote.ovenUpsideDownDeltaMin,
            parentBakeUuid = remote.parentBakeUuid,
            batchUuid = remote.batchUuid.ifBlank { local.batchUuid },
            version = remote.version.coerceAtLeast(1),
            shareWithFamily = remote.shareWithFamily,
            lastUpdatedByName = remote.lastUpdatedByName,
            tempSamples = remote.tempSamples.ifEmpty { local.tempSamples },
            forecastPoints = remote.forecastPoints.ifEmpty { local.forecastPoints }
        )
    }

    private fun reconstructFlourMix(rec: PersistedBakeRecord): FlourMixConfig {
        val preset = FlourMixPreset.fromId(rec.presetId)
        val flourRows = rec.ingredients.filter { it.category == "flour" }
        val seedRows = rec.ingredients.filter { it.category == "seed" }

        val whitePct = flourRows.firstOrNull { it.sku == IngredientSkus.FLOUR_WHEAT_WHITE }
            ?.let { (it.flourSharePct ?: it.bakersPct).roundToInt() }
        val wholePct = flourRows.firstOrNull { it.sku == IngredientSkus.FLOUR_WHEAT_WHOLEMEAL }
            ?.let { (it.flourSharePct ?: it.bakersPct).roundToInt() }
        val ryePct = flourRows.firstOrNull { it.sku == IngredientSkus.FLOUR_RYE_DARK }
            ?.let { (it.flourSharePct ?: it.bakersPct).roundToInt() }

        val seeds = seedRows.mapNotNull { row ->
            val pct = row.bakersPct.roundToInt()
            if (pct > 0 && SeedType.fromSku(row.sku) != null) {
                SeedAddition(sku = row.sku, bakerPct = pct)
            } else {
                null
            }
        }

        return if (whitePct != null || wholePct != null || ryePct != null) {
            val baseHydration = preset?.defaultHydrationPct ?: rec.hydrationPct
            FlourMixConfig(
                presetId = rec.presetId.ifBlank { FlourMixConfig.CUSTOM_PRESET_ID },
                whiteWheatPct = whitePct ?: 0,
                wholemealPct = wholePct ?: 0,
                ryePct = ryePct ?: 0,
                seeds = seeds,
                hydrationPct = rec.hydrationPct,
                basePresetHydrationPct = baseHydration,
                hydrationCustomized = rec.hydrationPct != baseHydration
            ).normalized()
        } else if (preset != null) {
            preset.toConfig().copy(hydrationPct = rec.hydrationPct).normalized()
        } else {
            FlourMixConfig.DEFAULT.copy(hydrationPct = rec.hydrationPct).normalized()
        }
    }

    fun attachLoafPhoto(bake: BakeSession, localPhotoPath: String): BakeSession =
        bake.copy(localPhotoPath = localPhotoPath, photoSynced = false)

    fun clearLoafPhoto(bake: BakeSession): BakeSession =
        bake.copy(localPhotoPath = null, photoSynced = false)

    fun shouldPollFamilyBakes(state: SourdoughState): Boolean =
        state.isSignedIn && state.familyState != null

    suspend fun syncBakePhotoIfNeeded(
        bake: BakeSession,
        baseUrl: String,
        syncRepository: BakeSyncRepository,
        readPhotoBytes: suspend (String) -> ByteArray?,
        missingFileError: String,
        authToken: String? = null,
        syncedVersion: Int? = null
    ): PhotoSyncOutcome {
        val photoPath = bake.localPhotoPath?.takeIf { it.isNotBlank() }
        if (photoPath == null || bake.photoSynced) {
            return PhotoSyncOutcome(
                photoSynced = bake.photoSynced,
                syncStatus = BakeSyncStatus.SYNCED,
                lastSyncError = null,
                syncedVersion = syncedVersion
            )
        }
        val bytes = readPhotoBytes(photoPath)
        if (bytes == null || bytes.isEmpty()) {
            return PhotoSyncOutcome(
                photoSynced = false,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = missingFileError,
                syncedVersion = syncedVersion
            )
        }
        return when (
            val photoRes = syncRepository.uploadBakePhoto(
                baseUrl = baseUrl,
                bakeUuid = bake.serverUuid,
                photoBytes = bytes,
                mimeType = "image/jpeg",
                caption = bake.name,
                authToken = authToken
            )
        ) {
            is BakeSyncResult.Success -> PhotoSyncOutcome(
                photoSynced = true,
                syncStatus = BakeSyncStatus.SYNCED,
                lastSyncError = null,
                syncedVersion = syncedVersion
            )
            is BakeSyncResult.Failure -> PhotoSyncOutcome(
                photoSynced = false,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = photoRes.message,
                syncedVersion = syncedVersion
            )
        }
    }

    suspend fun syncSingleBakeAndPhoto(
        bake: BakeSession,
        baseUrl: String,
        lang: AppLanguage,
        nowMs: Long,
        syncRepository: BakeSyncRepository,
        readPhotoBytes: suspend (String) -> ByteArray?,
        missingFileError: String,
        authToken: String? = null
    ): PhotoSyncOutcome {
        val payload = BakeSyncFormatter.buildBakeRecord(bake, lang, nowMs)
        return when (val res = syncRepository.upsertBake(baseUrl, payload, authToken = authToken)) {
            is BakeSyncResult.Success -> syncBakePhotoIfNeeded(
                bake = bake,
                baseUrl = baseUrl,
                syncRepository = syncRepository,
                readPhotoBytes = readPhotoBytes,
                missingFileError = missingFileError,
                authToken = authToken,
                syncedVersion = res.data.version
            )
            is BakeSyncResult.Failure -> PhotoSyncOutcome(
                photoSynced = bake.photoSynced,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = res.message,
                syncedVersion = null
            )
        }
    }
}

class SourdoughViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SourdoughApp
    private val dataStore = app.dataStore
    private val alarmScheduler = app.alarmScheduler
    private val syncRepository: BakeSyncRepository =
        if (app.bakeSyncRepository.googleWebClientId == BuildConfig.GOOGLE_WEB_CLIENT_ID) {
            app.bakeSyncRepository
        } else {
            BakeSyncRepository(googleWebClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID)
        }

    val googleWebClientId: String
        get() = syncRepository.googleWebClientId

    val state: StateFlow<SourdoughState> = dataStore.stateFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = SourdoughState()
    )

    private val _nowMs = MutableStateFlow(System.currentTimeMillis())
    val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

    private val _isDetectingTemp = MutableStateFlow(false)
    val isDetectingTemp: StateFlow<Boolean> = _isDetectingTemp.asStateFlow()

    private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessages: SharedFlow<String> = _toastMessages.asSharedFlow()

    private val _canPostNotifications = MutableStateFlow(NotificationHelper.canPostNotifications(application))
    val canPostNotifications: StateFlow<Boolean> = _canPostNotifications.asStateFlow()

    private val _serverHealthState = MutableStateFlow<ServerHealthUiState>(ServerHealthUiState.Idle)
    val serverHealthState: StateFlow<ServerHealthUiState> = _serverHealthState.asStateFlow()

    private val _statsState = MutableStateFlow<StatsUiState>(StatsUiState.Idle)
    val statsState: StateFlow<StatsUiState> = _statsState.asStateFlow()

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _leaderboardPeriod = MutableStateFlow("all")
    val leaderboardPeriod: StateFlow<String> = _leaderboardPeriod.asStateFlow()

    private val _leaderboardState = MutableStateFlow<LeaderboardUiState>(LeaderboardUiState.Idle)
    val leaderboardState: StateFlow<LeaderboardUiState> = _leaderboardState.asStateFlow()

    private val _inspectedUserStatsState = MutableStateFlow<InspectedUserStatsUiState>(InspectedUserStatsUiState.Idle)
    val inspectedUserStatsState: StateFlow<InspectedUserStatsUiState> = _inspectedUserStatsState.asStateFlow()

    private val _familyBakesState = MutableStateFlow<FamilyBakesUiState>(FamilyBakesUiState.Idle)
    val familyBakesState: StateFlow<FamilyBakesUiState> = _familyBakesState.asStateFlow()

    private val _familyActionBusy = MutableStateFlow(false)
    val familyActionBusy: StateFlow<Boolean> = _familyActionBusy.asStateFlow()

    private var pendingCameraFile: File? = null
    private val lastAutoTempRefreshMs = ConcurrentHashMap<String, Long>()
    private val familyPollingSubscribers = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMs.value = now
                checkForegroundTriggers(now)
                delay(500L)
            }
        }
        viewModelScope.launch {
            state
                .map { it.isSignedIn to it.familyState?.id }
                .distinctUntilChanged()
                .collect { (signedIn, familyId) ->
                    if (signedIn && familyId != null) {
                        refreshFamilyBakes(silent = true)
                    } else {
                        _familyBakesState.value = FamilyBakesUiState.Idle
                    }
                }
        }
        viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val current = state.value
                if (BakeSessionTransitions.shouldPollFamilyBakes(current)) {
                    refreshFamilyBakes(silent = true)
                }
            }
        }
    }

    fun setFamilyPollingVisible(visible: Boolean) {
        familyPollingSubscribers.value = if (visible) 1 else 0
        if (visible && state.value.isSignedIn && state.value.familyState != null) {
            refreshFamilyBakes(silent = true)
        }
    }

    fun refreshPermissionStatus() {
        _canPostNotifications.value = NotificationHelper.canPostNotifications(app)
        val current = state.value
        alarmScheduler.rescheduleAllBakes(current)
        if (current.feedReminderEnabled) {
            alarmScheduler.scheduleFeedReminder(current)
        }
        syncOngoingBakeNotification(current)
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        refreshPermissionStatus()
        val tr = Strings.forLang(state.value.lang)
        emitToast(if (granted) tr.toastNotifEnabled else tr.toastNotifDenied)
    }

    private suspend fun checkForegroundTriggers(now: Long) {
        val current = state.value
        for (bake in current.safeBakes) {
            checkForegroundTriggersForBake(current, bake, now)
        }
    }

    private suspend fun checkForegroundTriggersForBake(
        snapshot: SourdoughState,
        bake: BakeSession,
        now: Long
    ) {
        val startTs = bake.startTimestamp ?: return

        // Safety overtime alarm check after oven baking completes while bread is still unconfirmed
        if (bake.bakeStage == BakeStage.BAKING && bake.status == TimerStatus.FINISHED) {
            val timings = bake.currentTimings(now)
            val overtimeId = BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
            val overtimeTriggerAt =
                startTs + timings.totalBakingDurationMs + BakeAlarmTarget.OVEN_OVERTIME_DELAY_MS
            if (now >= overtimeTriggerAt &&
                BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in bake.checkedIds &&
                overtimeId !in bake.checkedIds &&
                overtimeId !in bake.triggeredIds
            ) {
                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.bakeStage != BakeStage.BAKING ||
                            BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN in b.checkedIds ||
                            overtimeId in b.triggeredIds
                        ) {
                            return@updateBake b
                        }
                        b.copy(
                            triggeredIds = b.triggeredIds + overtimeId,
                            activeAlertId = overtimeId
                        )
                    }
                }
                val updatedBake = updated.findBake(bake.id) ?: return
                val target = resolveAlarmTarget(overtimeId, updatedBake, now) ?: return
                fireAlarmForTarget(target, overtimeTriggerAt, updated, updatedBake)
                syncOngoingBakeNotification(updated, now)
            }
            return
        }

        if (bake.status != TimerStatus.RUNNING) return

        when (bake.bakeStage) {
            BakeStage.PREPARATION -> {
                val stageDurationMs = BakeAlarmTarget.AUTOLYSE_DURATION_MS
                val elapsed = bake.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = BakeAlarmTarget.TARGET_ID_AUTOLYSE
                if (targetId in bake.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.status != TimerStatus.RUNNING || b.bakeStage != BakeStage.PREPARATION) {
                            return@updateBake b
                        }
                        val nextAlertId = if (targetId !in b.checkedIds) targetId else b.activeAlertId
                        b.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = b.triggeredIds + targetId,
                            activeAlertId = nextAlertId
                        )
                    }
                }

                val updatedBake = updated.findBake(bake.id) ?: return
                if (targetId !in bake.checkedIds) {
                    val target = resolveAlarmTarget(targetId, updatedBake, now) ?: return
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.BULK_FERMENTATION -> {
                val lastRefresh = lastAutoTempRefreshMs[bake.id] ?: 0L
                if (now - lastRefresh >= BULK_AUTO_TEMP_REFRESH_INTERVAL_MS) {
                    lastAutoTempRefreshMs[bake.id] = now
                    viewModelScope.launch {
                        refreshBulkTemperatureIfNeeded(bake.id, now, force = false)
                    }
                }

                val steps = bake.scaledBulkSteps(now)
                val stageDurationMs = bake.currentTimings(now).bulkDurationMs
                val elapsed = bake.currentStageElapsedMs(now)
                val newlyDue = steps.filter { step ->
                    elapsed >= step.offsetMs && step.id !in bake.triggeredIds
                }

                if (newlyDue.isEmpty() && elapsed < stageDurationMs) return

                val latestDue = newlyDue.lastOrNull()
                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.status != TimerStatus.RUNNING || b.bakeStage != BakeStage.BULK_FERMENTATION) {
                            return@updateBake b
                        }
                        val newTriggered = b.triggeredIds + newlyDue.map { it.id }
                        val nextAlertId = if (latestDue != null && latestDue.id !in b.checkedIds) {
                            latestDue.id
                        } else {
                            b.activeAlertId
                        }
                        if (elapsed >= stageDurationMs) {
                            b.copy(
                                status = TimerStatus.FINISHED,
                                pausedElapsedMs = stageDurationMs,
                                triggeredIds = newTriggered,
                                activeAlertId = nextAlertId
                            )
                        } else {
                            b.copy(
                                triggeredIds = newTriggered,
                                activeAlertId = nextAlertId
                            )
                        }
                    }
                }

                val updatedBake = updated.findBake(bake.id) ?: return
                if (latestDue != null && latestDue.id !in bake.checkedIds) {
                    val target = BakeAlarmTarget.BulkStepTarget(latestDue)
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + latestDue.offsetMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.FIRST_SHAPING -> {
                val stageDurationMs = activeStageDurationMs(bake, now)
                val elapsed = bake.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = BakeAlarmTarget.TARGET_ID_FIRST_SHAPING
                if (targetId in bake.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.status != TimerStatus.RUNNING || b.bakeStage != BakeStage.FIRST_SHAPING) {
                            return@updateBake b
                        }
                        val nextAlertId = if (targetId !in b.checkedIds) targetId else b.activeAlertId
                        b.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = b.triggeredIds + targetId,
                            activeAlertId = nextAlertId
                        )
                    }
                }

                val updatedBake = updated.findBake(bake.id) ?: return
                if (targetId !in bake.checkedIds) {
                    val target = resolveAlarmTarget(targetId, updatedBake, now) ?: return
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.BAKING -> {
                val timings = bake.currentTimings(now)
                val stageDurationMs = timings.totalBakingDurationMs
                val elapsed = bake.currentStageElapsedMs(now)
                val newlyDuePhases = OvenPhase.entries.filter { phase ->
                    val targetId = BakeAlarmTarget.phaseTargetId(phase)
                    elapsed >= timings.ovenPhaseEndOffsetMs(phase) && targetId !in bake.triggeredIds
                }

                if (newlyDuePhases.isEmpty() && elapsed < stageDurationMs) return

                val latestPhase = newlyDuePhases.lastOrNull()
                val latestTargetId = latestPhase?.let { BakeAlarmTarget.phaseTargetId(it) }
                val livePhase = timings.ovenPhaseAtElapsedMs(elapsed)

                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.status != TimerStatus.RUNNING || b.bakeStage != BakeStage.BAKING) {
                            return@updateBake b
                        }
                        val newTriggered =
                            b.triggeredIds + newlyDuePhases.map { BakeAlarmTarget.phaseTargetId(it) }
                        val nextAlertId = if (latestTargetId != null && latestTargetId !in b.checkedIds) {
                            latestTargetId
                        } else {
                            b.activeAlertId
                        }
                        if (elapsed >= stageDurationMs) {
                            b.copy(
                                ovenPhase = OvenPhase.UPSIDE_DOWN,
                                status = TimerStatus.FINISHED,
                                pausedElapsedMs = stageDurationMs,
                                triggeredIds = newTriggered,
                                activeAlertId = nextAlertId
                            )
                        } else {
                            b.copy(
                                ovenPhase = livePhase,
                                triggeredIds = newTriggered,
                                activeAlertId = nextAlertId
                            )
                        }
                    }
                }

                val updatedBake = updated.findBake(bake.id) ?: return
                if (latestPhase != null && latestTargetId != null && latestTargetId !in bake.checkedIds) {
                    val target = resolveAlarmTarget(latestTargetId, updatedBake, now) ?: return
                    val scheduledAt =
                        (updatedBake.startTimestamp ?: now) + timings.ovenPhaseEndOffsetMs(latestPhase)
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.COMPLETED -> {
                val stageDurationMs = activeStageDurationMs(bake, now)
                val elapsed = bake.currentStageElapsedMs(now)
                if (elapsed < stageDurationMs) return

                val targetId = BakeAlarmTarget.TARGET_ID_COOLING
                if (targetId in bake.triggeredIds) return

                val updated = dataStore.updateState { s ->
                    s.updateBake(bake.id) { b ->
                        if (b.status != TimerStatus.RUNNING || b.bakeStage != BakeStage.COMPLETED) {
                            return@updateBake b
                        }
                        val nextAlertId = if (targetId !in b.checkedIds) targetId else b.activeAlertId
                        b.copy(
                            status = TimerStatus.FINISHED,
                            pausedElapsedMs = stageDurationMs,
                            triggeredIds = b.triggeredIds + targetId,
                            activeAlertId = nextAlertId
                        )
                    }
                }

                val updatedBake = updated.findBake(bake.id) ?: return
                if (targetId !in bake.checkedIds) {
                    val target = resolveAlarmTarget(targetId, updatedBake, now) ?: return
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.COLD_PROOF -> Unit
        }
    }

    private fun fireAlarmForTarget(
        target: BakeAlarmTarget,
        scheduledAtMs: Long,
        state: SourdoughState,
        bake: BakeSession
    ) {
        val bakeName = if (state.safeBakes.size > 1) bake.displayName(state.lang) else null
        try {
            AlarmPlaybackService.start(
                context = app,
                stepId = target.id,
                scheduledAtMs = scheduledAtMs,
                muted = state.muted,
                lang = state.lang,
                flourGrams = bake.flourGrams,
                loafCount = bake.loafCount,
                bakeId = bake.id,
                bakeName = bakeName,
                ringtoneUri = state.alarmRingtoneUri
            )
        } catch (_: Exception) {
            NotificationHelper.showFallbackNotification(
                context = app,
                target = target,
                scheduledAtMs = scheduledAtMs,
                lang = state.lang,
                muted = state.muted,
                bakeId = bake.id,
                bakeName = bakeName
            )
        }
    }

    // ---------------------------------------------------------------------
    // Multi-bake management
    // ---------------------------------------------------------------------

    fun selectBake(bakeId: String) {
        if (state.value.safeBakes.none { it.id == bakeId }) return
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                if (s.safeBakes.any { it.id == bakeId }) {
                    s.copy(activeBakeId = bakeId)
                } else {
                    s
                }
            }
            syncOngoingBakeNotification(updated)
        }
    }

    fun addNewBake() {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        if (current.safeBakes.size >= BakeSession.MAX_CONCURRENT_BAKES) {
            emitToast(tr.toastMaxBakes)
            return
        }
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            var createdName = ""
            val updated = dataStore.updateState { s ->
                val list = s.safeBakes
                if (list.size >= BakeSession.MAX_CONCURRENT_BAKES) return@updateState s
                val nextSlot = BakeSession.allocateNextSlot(list)
                val newId = "bake-${nextSlot + 1}-$now"
                val newBake = BakeSession(
                    id = newId,
                    slot = nextSlot,
                    createdAtMs = now,
                    flourGrams = s.activeBake.flourGrams,
                    loafCount = s.activeBake.loafCount,
                    flourMix = s.activeBake.flourMix,
                    bakeStage = BakeStage.PREPARATION,
                    serverUuid = UUID.randomUUID().toString()
                )
                createdName = newBake.displayName(s.lang, fallbackIndex = nextSlot + 1)
                s.copy(
                    bakes = list + newBake,
                    activeBakeId = newId
                )
            }
            if (createdName.isNotEmpty()) {
                syncOngoingBakeNotification(updated, now)
                emitToast(tr.toastBakeAdded(createdName))
            }
        }
    }

    fun removeBake(bakeId: String) {
        val current = state.value
        val list = current.safeBakes
        if (list.size <= 1) return
        val targetBake = list.firstOrNull { it.id == bakeId } ?: return
        val tr = Strings.forLang(current.lang)
        val removedName = targetBake.displayName(current.lang)
        val removedPhotoPath = targetBake.localPhotoPath

        alarmScheduler.cancelBakeAlarms(targetBake.slot)
        lastAutoTempRefreshMs.remove(bakeId)
        if (targetBake.activeAlertId != null) {
            AlarmPlaybackService.stop(app)
        }

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                val remaining = s.safeBakes.filterNot { it.id == bakeId }
                if (remaining.isEmpty()) return@updateState s
                val nextActive = if (s.activeBakeId == bakeId) remaining.first().id else s.activeBakeId
                s.copy(
                    bakes = remaining,
                    activeBakeId = nextActive
                )
            }
            if (!removedPhotoPath.isNullOrBlank()) {
                launch(Dispatchers.IO) { PhotoStorageHelper.deletePhotoFile(removedPhotoPath) }
            }
            syncOngoingBakeNotification(updated)
            emitToast(tr.toastBakeRemoved(removedName))
        }
    }

    // ---------------------------------------------------------------------
    // Global settings
    // ---------------------------------------------------------------------

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            val updated = dataStore.updateState { it.copy(lang = lang) }
            NotificationHelper.ensureChannels(app, lang)
            syncOngoingBakeNotification(updated)
        }
    }

    fun setActiveTab(tab: AppTab) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(activeTab = tab) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(themeMode = mode) }
        }
    }

    fun setChristmasMode(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.updateState { it.copy(christmasMode = enabled) }
            LauncherIconManager.applyChristmasIcon(app, enabled)
        }
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            dataStore.updateState { s -> s.copy(themeMode = s.themeMode.next()) }
        }
    }

    // ---------------------------------------------------------------------
    // Active-bake actions (scoped cleanly to activeBakeId)
    // ---------------------------------------------------------------------

    fun setScale(scale: Int) {
        val loaves = if (scale == 2) 2 else 1
        setFlourAndLoaves(500 * loaves, loaves)
    }

    fun setFlourGrams(grams: Int) {
        if (state.value.isScalingLocked()) return
        val clamped = ScalingCalculator.clampFlourGrams(grams)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.updateActiveBake { b ->
                    if (b.isScalingLocked()) return@updateActiveBake b
                    b.copy(flourGrams = clamped)
                }
            }
        }
    }

    fun adjustFlourGrams(delta: Int) {
        setFlourGrams(state.value.flourGrams + delta)
    }

    fun setLoafCount(count: Int) {
        if (state.value.isScalingLocked()) return
        val clamped = ScalingCalculator.clampLoafCount(count)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.updateActiveBake { b ->
                    if (b.isScalingLocked()) return@updateActiveBake b
                    b.copy(loafCount = clamped)
                }
            }
        }
    }

    private fun setFlourAndLoaves(flourGrams: Int, loafCount: Int) {
        if (state.value.isScalingLocked()) return
        val clampedFlour = ScalingCalculator.clampFlourGrams(flourGrams)
        val clampedLoaves = ScalingCalculator.clampLoafCount(loafCount)
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.updateActiveBake { b ->
                    if (b.isScalingLocked()) return@updateActiveBake b
                    b.copy(flourGrams = clampedFlour, loafCount = clampedLoaves)
                }
            }
        }
    }

    private fun canEditTemperature(bake: BakeSession): Boolean =
        !bake.isScalingLocked() ||
            (bake.bakeStage == BakeStage.BULK_FERMENTATION && bake.status != TimerStatus.FINISHED)

    fun setAmbientTempC(tempC: Double) {
        val activeBake = state.value.activeBake
        if (!canEditTemperature(activeBake)) return
        val clamped = ScalingCalculator.clampAmbientTempC(tempC)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                if (!canEditTemperature(b)) return@persistSessionChange b
                BakeWorkflowTransitions.recordTemperatureChange(b, clamped, now)
            }
            val updatedBake = updated.findBake(activeBake.id) ?: return@launch
            if (updatedBake.bakeStage == BakeStage.BULK_FERMENTATION &&
                updatedBake.status == TimerStatus.RUNNING
            ) {
                alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                syncOngoingBakeNotification(updated, now)
            }
            syncIfSharedWithFamily(updated, updatedBake)
        }
    }

    fun adjustAmbientTempC(deltaC: Double) {
        setAmbientTempC(state.value.ambientTempC + deltaC)
    }

    fun detectAmbientTemp(onRequestLocationPermission: () -> Unit) {
        val activeBake = state.value.activeBake
        if (!canEditTemperature(activeBake) || _isDetectingTemp.value) return
        val activeId = activeBake.id
        val tr = Strings.forLang(state.value.lang)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            _isDetectingTemp.value = true
            try {
                when (val result = AmbientTemperatureRepository.detectTemperature(app)) {
                    is AmbientTempResult.SensorReading -> {
                        val updated = persistSessionChange(activeId) { b ->
                            if (!canEditTemperature(b)) return@persistSessionChange b
                            BakeWorkflowTransitions.recordTemperatureChange(b, result.tempC, now)
                        }
                        val updatedBake = updated.findBake(activeId)
                        if (updatedBake != null &&
                            updatedBake.bakeStage == BakeStage.BULK_FERMENTATION &&
                            updatedBake.status == TimerStatus.RUNNING
                        ) {
                            alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                            syncOngoingBakeNotification(updated, now)
                        }
                        syncIfSharedWithFamily(updated, updatedBake)
                        emitToast(tr.extras.toastTempFromSensor(formatTempC(result.tempC)))
                    }
                    is AmbientTempResult.WeatherReading -> {
                        val updated = persistSessionChange(activeId) { b ->
                            if (!canEditTemperature(b)) return@persistSessionChange b
                            BakeWorkflowTransitions.recordTemperatureChange(
                                bake = b,
                                newTempC = result.estimatedKitchenTempC,
                                nowMs = now,
                                newForecastPoints = result.hourlyForecast
                            )
                        }
                        val updatedBake = updated.findBake(activeId)
                        if (updatedBake != null &&
                            updatedBake.bakeStage == BakeStage.BULK_FERMENTATION &&
                            updatedBake.status == TimerStatus.RUNNING
                        ) {
                            alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                            syncOngoingBakeNotification(updated, now)
                        }
                        syncIfSharedWithFamily(updated, updatedBake)
                        emitToast(
                            tr.extras.toastTempFromWeather(
                                formatTempC(result.outdoorTempC),
                                formatTempC(result.estimatedKitchenTempC)
                            )
                        )
                    }
                    AmbientTempResult.PermissionRequired -> {
                        onRequestLocationPermission()
                    }
                    is AmbientTempResult.Unavailable -> {
                        emitToast(tr.extras.toastTempUnavailable)
                    }
                }
            } finally {
                _isDetectingTemp.value = false
            }
        }
    }

    private suspend fun refreshBulkTemperatureIfNeeded(
        bakeId: String,
        nowMs: Long,
        force: Boolean = false
    ) {
        val current = state.value
        val bake = current.findBake(bakeId) ?: return
        if (bake.bakeStage != BakeStage.BULK_FERMENTATION || bake.status != TimerStatus.RUNNING) return

        val lastRefresh = lastAutoTempRefreshMs[bakeId] ?: 0L
        if (!force && nowMs - lastRefresh < BULK_AUTO_TEMP_REFRESH_INTERVAL_MS) return

        val hasSensor = AmbientTemperatureRepository.hasAmbientTemperatureSensor(app)
        val hasLoc = AmbientTemperatureRepository.hasLocationPermission(app)
        if (!hasSensor && !hasLoc) return

        lastAutoTempRefreshMs[bakeId] = nowMs
        when (val result = AmbientTemperatureRepository.detectTemperature(app)) {
            is AmbientTempResult.SensorReading -> {
                val updated = persistSessionChange(bakeId) { b ->
                    if (b.bakeStage != BakeStage.BULK_FERMENTATION || b.status != TimerStatus.RUNNING) {
                        return@persistSessionChange b
                    }
                    BakeWorkflowTransitions.recordTemperatureChange(b, result.tempC, nowMs)
                }
                val updatedBake = updated.findBake(bakeId) ?: return
                alarmScheduler.scheduleAlarmsForBake(updatedBake, nowMs)
                syncOngoingBakeNotification(updated, nowMs)
                syncIfSharedWithFamily(updated, updatedBake)
            }
            is AmbientTempResult.WeatherReading -> {
                val updated = persistSessionChange(bakeId) { b ->
                    if (b.bakeStage != BakeStage.BULK_FERMENTATION || b.status != TimerStatus.RUNNING) {
                        return@persistSessionChange b
                    }
                    BakeWorkflowTransitions.recordTemperatureChange(
                        bake = b,
                        newTempC = result.estimatedKitchenTempC,
                        nowMs = nowMs,
                        newForecastPoints = result.hourlyForecast
                    )
                }
                val updatedBake = updated.findBake(bakeId) ?: return
                alarmScheduler.scheduleAlarmsForBake(updatedBake, nowMs)
                syncOngoingBakeNotification(updated, nowMs)
                syncIfSharedWithFamily(updated, updatedBake)
            }
            else -> Unit
        }
    }

    private fun formatTempC(tempC: Double): String {
        val rounded = kotlin.math.round(tempC * 10.0) / 10.0
        return if (rounded % 1.0 == 0.0) {
            "${rounded.toInt()}°C"
        } else {
            String.format(java.util.Locale.US, "%.1f°C", rounded)
        }
    }

    private suspend fun persistSessionChange(
        bakeId: String,
        transform: (BakeSession) -> BakeSession
    ): SourdoughState = dataStore.updateBakeExtras(bakeId, transform)

    fun selectFlourMixPreset(preset: FlourMixPreset) {
        val activeBake = state.value.activeBake
        if (activeBake.isScalingLocked()) return
        viewModelScope.launch {
            persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.selectFlourMixPreset(b, preset)
            }
        }
    }

    fun adjustFlourPct(target: FlourAdjustTarget, deltaPct: Int) {
        val activeBake = state.value.activeBake
        if (activeBake.isScalingLocked()) return
        viewModelScope.launch {
            persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.adjustFlourPct(b, target, deltaPct)
            }
        }
    }

    fun adjustSeedPct(seedType: SeedType, deltaPct: Int) {
        val activeBake = state.value.activeBake
        if (activeBake.isScalingLocked()) return
        viewModelScope.launch {
            persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.adjustSeedPct(b, seedType, deltaPct)
            }
        }
    }

    fun adjustHydrationPct(deltaPct: Double) {
        val activeBake = state.value.activeBake
        if (activeBake.isScalingLocked()) return
        viewModelScope.launch {
            persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.adjustHydrationPct(b, deltaPct)
            }
        }
    }

    fun prepareCameraCaptureForActiveBake(onUriReady: (Uri) -> Unit) {
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            val (_, ensuredBake) = ensureBakeServerUuid(activeId)
            val bake = ensuredBake ?: return@launch
            val (uri, tempFile) = PhotoStorageHelper.createCameraCaptureUri(app, bake.serverUuid)
            pendingCameraFile = tempFile
            onUriReady(uri)
        }
    }

    fun attachLoafPhotoFromUri(uri: Uri) {
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            val (ensuredState, ensuredBake) = ensureBakeServerUuid(activeId)
            val bake = ensuredBake ?: return@launch
            val tr = Strings.forLang(ensuredState.lang)
            val oldPath = bake.localPhotoPath
            val savedPath = PhotoStorageHelper.savePickedOrCapturedPhoto(app, uri, bake.serverUuid)
            pendingCameraFile?.let { file ->
                launch(Dispatchers.IO) { runCatching { file.delete() } }
                pendingCameraFile = null
            }
            if (savedPath.isNullOrBlank()) {
                emitToast(tr.extras.toastPhotoError)
                return@launch
            }
            persistSessionChange(bake.id) { b ->
                BakeSessionTransitions.attachLoafPhoto(b, savedPath)
            }
            if (!oldPath.isNullOrBlank() && oldPath != savedPath) {
                launch(Dispatchers.IO) { PhotoStorageHelper.deletePhotoFile(oldPath) }
            }
            emitToast(tr.extras.toastPhotoAttached)
        }
    }

    fun clearLoafPhoto() {
        val current = state.value
        val activeBake = current.activeBake
        val oldPath = activeBake.localPhotoPath
        val tr = Strings.forLang(current.lang)
        viewModelScope.launch {
            persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.clearLoafPhoto(b)
            }
            if (!oldPath.isNullOrBlank()) {
                launch(Dispatchers.IO) { PhotoStorageHelper.deletePhotoFile(oldPath) }
            }
            emitToast(tr.extras.toastPhotoRemoved)
        }
    }

    fun toggleIngredient(ingredientId: String) {
        viewModelScope.launch {
            dataStore.updateState { s ->
                s.updateActiveBake { b ->
                    val updated = if (ingredientId in b.checkedIngredients) {
                        b.checkedIngredients - ingredientId
                    } else {
                        b.checkedIngredients + ingredientId
                    }
                    b.copy(checkedIngredients = updated)
                }
            }
        }
    }

    fun startOrPauseTimer(onRequestReset: () -> Unit) {
        val current = state.value
        val activeBake = current.activeBake
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        val stageDurationMs = activeBake.currentStageDurationMs(now)

        when (activeBake.status) {
            TimerStatus.IDLE -> {
                viewModelScope.launch {
                    val updated = dataStore.updateState { s ->
                        s.updateBake(activeBake.id) { b ->
                            val seededSamples = if (b.bakeStage == BakeStage.BULK_FERMENTATION && b.tempSamples.isEmpty()) {
                                listOf(TempSample(0L, b.ambientTempC))
                            } else {
                                b.tempSamples
                            }
                            b.copy(
                                status = TimerStatus.RUNNING,
                                startTimestamp = now,
                                pausedElapsedMs = 0L,
                                tempSamples = seededSamples
                            )
                        }
                    }
                    val updatedBake = updated.findBake(activeBake.id) ?: return@launch
                    alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                    syncOngoingBakeNotification(updated, now)
                    if (updatedBake.bakeStage == BakeStage.BULK_FERMENTATION) {
                        launch { refreshBulkTemperatureIfNeeded(updatedBake.id, now, force = true) }
                    }
                    syncIfSharedWithFamily(updated, updatedBake)
                    emitToast(
                        if (updatedBake.bakeStage == BakeStage.BULK_FERMENTATION) {
                            tr.toastStarted
                        } else {
                            tr.toastStageStarted
                        }
                    )
                }
            }
            TimerStatus.PAUSED -> {
                viewModelScope.launch {
                    val updated = dataStore.updateState { s ->
                        s.updateBake(activeBake.id) { b ->
                            val newStart = now - b.pausedElapsedMs
                            b.copy(
                                status = TimerStatus.RUNNING,
                                startTimestamp = newStart
                            )
                        }
                    }
                    val updatedBake = updated.findBake(activeBake.id) ?: return@launch
                    alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                    syncOngoingBakeNotification(updated, now)
                    syncIfSharedWithFamily(updated, updatedBake)
                    emitToast(tr.toastResumed)
                }
            }
            TimerStatus.RUNNING -> {
                viewModelScope.launch {
                    val elapsed = activeBake.currentStageElapsedMs(now).coerceIn(0L, stageDurationMs)
                    val updated = dataStore.updateState { s ->
                        s.updateBake(activeBake.id) { b ->
                            b.copy(
                                status = TimerStatus.PAUSED,
                                pausedElapsedMs = elapsed
                            )
                        }
                    }
                    alarmScheduler.cancelBakeAlarms(activeBake.slot)
                    if (activeBake.activeAlertId != null) {
                        AlarmPlaybackService.stop(app)
                    }
                    syncOngoingBakeNotification(updated, now)
                    syncIfSharedWithFamily(updated, updated.findBake(activeBake.id))
                    emitToast(tr.toastPaused)
                }
            }
            TimerStatus.FINISHED -> {
                onRequestReset()
            }
        }
    }

    fun proceedToBulkFermentation() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.PREPARATION) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toBulkFermentation(b, now)
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun resetAutolyseTimer() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.PREPARATION) return
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.updateBake(activeBake.id) { b ->
                    if (b.bakeStage != BakeStage.PREPARATION) return@updateBake b
                    b.copy(
                        status = TimerStatus.IDLE,
                        startTimestamp = null,
                        pausedElapsedMs = 0L,
                        checkedIds = emptySet(),
                        triggeredIds = emptySet(),
                        activeAlertId = null
                    )
                }
            }
            syncOngoingBakeNotification(updated)
            syncIfSharedWithFamily(updated, updated.findBake(activeBake.id))
        }
    }

    fun proceedToFirstShaping() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.BULK_FERMENTATION) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toFirstShaping(b, now)
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun proceedToSecondShaping() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.FIRST_SHAPING) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toColdProof(b, now)
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun putInFridgeStartChronometer() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.COLD_PROOF) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.updateBake(activeBake.id) { b ->
                    if (b.bakeStage != BakeStage.COLD_PROOF) return@updateBake b
                    b.copy(
                        bakeStage = BakeStage.COLD_PROOF,
                        fridgeStartTimestamp = now,
                        status = TimerStatus.RUNNING,
                        startTimestamp = now,
                        pausedElapsedMs = 0L,
                        checkedIds = emptySet(),
                        triggeredIds = emptySet(),
                        activeAlertId = null
                    )
                }
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun startBaking() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.COLD_PROOF) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toBaking(b, now)
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun adjustOvenPhaseMinutes(phase: OvenPhase, deltaMin: Int) {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.BAKING || activeBake.status == TimerStatus.FINISHED) return
        val now = System.currentTimeMillis()

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.adjustOvenPhaseMinutes(b, phase, deltaMin, now)
            }
            val updatedBake = updated.findBake(activeBake.id) ?: return@launch
            if (updatedBake.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
            }
            syncOngoingBakeNotification(updated, now)
            syncIfSharedWithFamily(updated, updatedBake)
        }
    }

    fun bakeOneLoafFromFridge() {
        val current = state.value
        val activeBake = current.activeBake
        if (activeBake.bakeStage != BakeStage.COLD_PROOF) return
        if (activeBake.loafCount <= 1) {
            startBaking()
            return
        }
        val tr = Strings.forLang(current.lang)
        if (current.safeBakes.size >= BakeSession.MAX_CONCURRENT_BAKES) {
            emitToast(tr.toastMaxBakes)
            return
        }

        val now = System.currentTimeMillis()
        viewModelScope.launch {
            var remainingAfterSplit = 0
            var spawnedId: String? = null
            val updated = dataStore.updateState { s ->
                val split = BakeSessionTransitions.splitOneLoafToBaking(s, activeBake.id, now)
                    ?: return@updateState s
                spawnedId = split.activeBakeId
                remainingAfterSplit = split.findBake(activeBake.id)?.loafCount ?: 0
                split
            }
            val childId = spawnedId
            if (childId != null) {
                syncOngoingBakeNotification(updated, now)
                emitToast(tr.extras.toastLoafSplitToOven(remainingAfterSplit))
                launch { syncPairAtomically(listOf(activeBake.id, childId), now) }
            } else {
                emitToast(tr.toastMaxBakes)
            }
        }
    }

    private suspend fun syncPairAtomically(bakeIds: List<String>, nowMs: Long) {
        val current = dataStore.getCurrentState()
        val pairBakes = bakeIds.mapNotNull { current.findBake(it) }
        if (pairBakes.isEmpty()) return
        val payloads = pairBakes.map { BakeSyncFormatter.buildBakeRecord(it, current.lang, nowMs) }
        val idsSet = bakeIds.toSet()
        dataStore.updateState { s ->
            s.copy(
                bakes = s.safeBakes.map { b ->
                    if (b.id in idsSet) b.copy(syncStatus = BakeSyncStatus.SYNCING, lastSyncError = null) else b
                }
            )
        }
        when (val res = syncRepository.syncBakes(current.serverBaseUrl, payloads, authToken = current.authToken)) {
            is BakeSyncResult.Success -> {
                val remoteByUuid = res.data.bakes.associateBy { it.bakeUuid }
                dataStore.updateState { s ->
                    s.copy(
                        bakes = s.safeBakes.map { b ->
                            if (b.id !in idsSet) return@map b
                            val remote = remoteByUuid[b.serverUuid]
                            b.copy(
                                syncStatus = BakeSyncStatus.SYNCED,
                                lastSyncError = null,
                                version = remote?.version ?: b.version
                            )
                        }
                    )
                }
            }
            is BakeSyncResult.Failure -> {
                dataStore.updateState { s ->
                    s.copy(
                        bakes = s.safeBakes.map { b ->
                            if (b.id in idsSet) {
                                b.copy(syncStatus = BakeSyncStatus.FAILED, lastSyncError = res.message)
                            } else {
                                b
                            }
                        }
                    )
                }
            }
        }
    }

    fun proceedToCooling() {
        val current = state.value
        val activeBake = current.activeBake
        if (activeBake.bakeStage != BakeStage.BAKING) return
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toCooling(b, now)
            }
            val updatedBake = updated.findBake(activeBake.id) ?: return@launch
            alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
            syncOngoingBakeNotification(updated, now)
            emitToast(tr.toastStageStarted)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun finishBake() {
        val activeBake = state.value.activeBake
        if (activeBake.bakeStage != BakeStage.BAKING && activeBake.bakeStage != BakeStage.COMPLETED) return
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) AlarmPlaybackService.stop(app)

        viewModelScope.launch {
            val updated = persistSessionChange(activeBake.id) { b ->
                BakeSessionTransitions.toFinished(b, now)
            }
            syncOngoingBakeNotification(updated, now)
            launch { syncBakeInternal(activeBake.id, showToast = false) }
        }
    }

    fun toggleStepChecked(stepId: Int) {
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val activeBake = state.value.activeBake
            val isCurrentlyChecked = stepId in activeBake.checkedIds
            val updated = dataStore.updateState { s ->
                s.updateBake(activeBake.id) { b ->
                    if (!isCurrentlyChecked) {
                        val clearAlert = b.activeAlertId == stepId
                        b.copy(
                            checkedIds = b.checkedIds + stepId,
                            activeAlertId = if (clearAlert) null else b.activeAlertId
                        )
                    } else {
                        b.copy(checkedIds = b.checkedIds - stepId)
                    }
                }
            }
            if (!isCurrentlyChecked && activeBake.activeAlertId == stepId) {
                AlarmPlaybackService.stop(app)
            }
            val updatedBake = updated.findBake(activeBake.id) ?: return@launch
            if (updatedBake.status == TimerStatus.RUNNING) {
                alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                if (!isCurrentlyChecked &&
                    updatedBake.bakeStage == BakeStage.BULK_FERMENTATION &&
                    stepId in 1..BULK_FOLD_COUNT
                ) {
                    launch { refreshBulkTemperatureIfNeeded(updatedBake.id, now, force = true) }
                }
            }
            syncOngoingBakeNotification(updated, now)
            syncIfSharedWithFamily(updated, updatedBake)
        }
    }

    fun acknowledgeActiveAlert(bakeId: String? = null) {
        val current = state.value
        val alertingBake = if (bakeId != null) {
            current.findBake(bakeId)
        } else {
            current.activeBake.takeIf { it.activeAlertId != null } ?: current.firstAlertingBake()
        } ?: return
        val alertId = alertingBake.activeAlertId ?: return
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()

        AlarmPlaybackService.stop(app)
        if (alertId == BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN ||
            alertId == BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
        ) {
            alarmScheduler.cancelOvenOvertimeAlarm(alertingBake.slot)
        }
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.updateBake(alertingBake.id) { b ->
                    b.copy(
                        checkedIds = b.checkedIds + alertId,
                        activeAlertId = null
                    )
                }
            }
            val updatedBake = updated.findBake(alertingBake.id)
            if (updatedBake != null &&
                updatedBake.bakeStage == BakeStage.BULK_FERMENTATION &&
                updatedBake.status == TimerStatus.RUNNING &&
                alertId in 1..BULK_FOLD_COUNT
            ) {
                launch { refreshBulkTemperatureIfNeeded(updatedBake.id, now, force = true) }
            }
            syncOngoingBakeNotification(updated, now)
            syncIfSharedWithFamily(updated, updatedBake)
            emitToast(tr.toastStepAck)
        }
    }

    fun silenceActiveAlert(bakeId: String? = null) {
        val current = state.value
        val alertingBake = if (bakeId != null) {
            current.findBake(bakeId)
        } else {
            current.activeBake.takeIf { it.activeAlertId != null } ?: current.firstAlertingBake()
        } ?: return
        val tr = Strings.forLang(current.lang)
        AlarmPlaybackService.stop(app)
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.updateBake(alertingBake.id) { b ->
                    b.copy(activeAlertId = null)
                }
            }
            syncIfSharedWithFamily(updated, updated.findBake(alertingBake.id))
            emitToast(tr.toastSilenced)
        }
    }

    fun toggleMute() {
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(muted = !s.muted)
            }
            if (updated.muted) {
                AlarmPlaybackService.stop(app)
            }
        }
    }

    fun unmuteSound() {
        viewModelScope.launch {
            dataStore.updateState { s -> s.copy(muted = false) }
        }
    }

    fun updateFeedReminder(enabled: Boolean, hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(
                    feedReminderEnabled = enabled,
                    feedReminderHour = safeHour,
                    feedReminderMinute = safeMinute
                )
            }
            if (updated.feedReminderEnabled) {
                alarmScheduler.scheduleFeedReminder(updated)
                val formatted = "%02d:%02d".format(java.util.Locale.US, safeHour, safeMinute)
                emitToast(Strings.forLang(updated.lang).toastFeedReminderSaved(formatted))
            } else {
                alarmScheduler.cancelFeedReminder()
                emitToast(Strings.forLang(updated.lang).toastFeedReminderDisabled)
            }
        }
    }

    fun performReset() {
        val current = state.value
        val activeBake = current.activeBake
        val oldPhotoPath = activeBake.localPhotoPath
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        lastAutoTempRefreshMs.remove(activeBake.id)
        if (activeBake.activeAlertId != null) {
            AlarmPlaybackService.stop(app)
        }
        viewModelScope.launch {
            val updated = dataStore.updateState { s -> s.afterReset(now) }
            if (!oldPhotoPath.isNullOrBlank()) {
                launch(Dispatchers.IO) { PhotoStorageHelper.deletePhotoFile(oldPhotoPath) }
            }
            syncOngoingBakeNotification(updated, now)
            emitToast(tr.toastReset)
        }
    }

    fun setAlarmRingtone(uri: String?, title: String?) {
        val cleanUri = uri?.takeIf { it.isNotBlank() }
        val cleanTitle = title?.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(
                    alarmRingtoneUri = cleanUri,
                    alarmRingtoneTitle = cleanTitle
                )
            }
            val tr = Strings.forLang(updated.lang)
            if (cleanUri == null) {
                emitToast(tr.toastRingtoneReset)
            } else {
                emitToast(tr.toastRingtoneUpdated(cleanTitle ?: tr.defaultRingtoneLabel))
            }
        }
    }

    fun updateActiveBakeName(name: String) {
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.updateBake(activeId) { b -> b.copy(name = name) }
            }
            syncOngoingBakeNotification(updated)
        }
    }

    fun checkServerHealth(customUrl: String? = null) {
        val targetUrl = BakeSyncFormatter.normalizeBaseUrl(
            customUrl ?: state.value.serverBaseUrl
        )
        viewModelScope.launch {
            _serverHealthState.value = ServerHealthUiState.Checking
            when (val res = syncRepository.checkHealth(targetUrl)) {
                is BakeSyncResult.Success -> {
                    _serverHealthState.value = ServerHealthUiState.Connected(res.data.schemaVersion)
                }
                is BakeSyncResult.Failure -> {
                    _serverHealthState.value = ServerHealthUiState.Offline(res.message)
                }
            }
        }
    }

    fun updateServerBaseUrl(rawUrl: String) {
        val normalized = BakeSyncFormatter.normalizeBaseUrl(rawUrl)
        viewModelScope.launch {
            val updated = dataStore.updateState { s ->
                s.copy(serverBaseUrl = normalized)
            }
            _serverHealthState.value = ServerHealthUiState.Idle
            emitToast(Strings.forLang(updated.lang).toastServerSaved)
        }
    }

    fun loadStats(limit: Int = 12) {
        val current = state.value
        val baseUrl = current.serverBaseUrl
        val authToken = current.authToken
        viewModelScope.launch {
            _statsState.value = StatsUiState.Loading
            when (val res = syncRepository.fetchStats(baseUrl, limit, authToken = authToken)) {
                is BakeSyncResult.Success -> {
                    _statsState.value = StatsUiState.Loaded(res.data)
                }
                is BakeSyncResult.Failure -> {
                    _statsState.value = StatsUiState.Error(
                        message = res.message,
                        isOffline = res.isOffline
                    )
                }
            }
        }
    }

    suspend fun fetchBakePhotoBytes(pathOrUrl: String): BakeSyncResult<ByteArray> {
        val current = state.value
        return syncRepository.fetchBakePhotoBytes(
            baseUrl = current.serverBaseUrl,
            pathOrUrl = pathOrUrl,
            authToken = current.authToken
        )
    }

    fun syncActiveBake() {
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            syncBakeInternal(activeId, showToast = true)
        }
    }

    fun restoreActiveBakesFromServer(overrideUrl: String? = null) {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val url = BakeSyncFormatter.normalizeBaseUrl(overrideUrl ?: current.serverBaseUrl)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            when (val res = syncRepository.listBakes(url, authToken = current.authToken)) {
                is BakeSyncResult.Success -> {
                    var restoredCount = 0
                    val updated = dataStore.updateState { s ->
                        val (nextState, count) = BakeSessionTransitions.restoreActiveBakesFromServer(
                            state = s,
                            remoteBakes = res.data,
                            nowMs = now
                        )
                        restoredCount = count
                        nextState
                    }
                    if (restoredCount > 0) {
                        for (b in updated.safeBakes) {
                            if (b.status == TimerStatus.RUNNING) {
                                alarmScheduler.scheduleAlarmsForBake(b, now)
                            }
                        }
                        syncOngoingBakeNotification(updated, now)
                        emitToast(tr.extras.toastRestoredBakes(restoredCount))
                    } else {
                        emitToast(tr.extras.toastRestoreNoneFound)
                    }
                }
                is BakeSyncResult.Failure -> {
                    emitToast(tr.extras.toastRestoreFailed(res.message))
                }
            }
        }
    }

    fun syncAllBakes() {
        viewModelScope.launch {
            val ensuredState = ensureAllBakesServerUuid()
            val bakes = ensuredState.safeBakes
            val tr = Strings.forLang(ensuredState.lang)
            val nowMs = System.currentTimeMillis()
            val ids = bakes.map { it.id }.toSet()

            dataStore.updateState { s ->
                s.copy(
                    bakes = s.safeBakes.map { b ->
                        if (b.id in ids) {
                            b.copy(syncStatus = BakeSyncStatus.SYNCING, lastSyncError = null)
                        } else {
                            b
                        }
                    }
                )
            }

            val payloads = bakes.map { BakeSyncFormatter.buildBakeRecord(it, ensuredState.lang, nowMs) }
            when (val res = syncRepository.syncBakes(ensuredState.serverBaseUrl, payloads, authToken = ensuredState.authToken)) {
                is BakeSyncResult.Success -> {
                    val remoteByUuid = res.data.bakes.associateBy { it.bakeUuid }
                    val outcomesById = LinkedHashMap<String, PhotoSyncOutcome>()
                    for (b in bakes) {
                        outcomesById[b.id] = BakeSessionTransitions.syncBakePhotoIfNeeded(
                            bake = b,
                            baseUrl = ensuredState.serverBaseUrl,
                            syncRepository = syncRepository,
                            readPhotoBytes = PhotoStorageHelper::readPhotoBytes,
                            missingFileError = tr.extras.photoUploadFailed,
                            authToken = ensuredState.authToken
                        )
                    }
                    dataStore.updateState { s ->
                        s.copy(
                            bakes = s.safeBakes.map { b ->
                                val outcome = outcomesById[b.id] ?: return@map b
                                val remote = remoteByUuid[b.serverUuid]
                                b.copy(
                                    photoSynced = outcome.photoSynced,
                                    syncStatus = outcome.syncStatus,
                                    lastSyncError = outcome.lastSyncError,
                                    version = remote?.version ?: b.version
                                )
                            }
                        )
                    }
                    val firstError = outcomesById.values.firstOrNull {
                        it.syncStatus == BakeSyncStatus.FAILED
                    }?.lastSyncError
                    if (firstError != null) {
                        emitToast(tr.toastSyncFailed(firstError))
                    } else {
                        emitToast(tr.toastSyncSuccess(res.data.syncedCount))
                    }
                }
                is BakeSyncResult.Failure -> {
                    dataStore.updateState { s ->
                        s.copy(
                            bakes = s.safeBakes.map { b ->
                                if (b.id in ids) {
                                    b.copy(syncStatus = BakeSyncStatus.FAILED, lastSyncError = res.message)
                                } else {
                                    b
                                }
                            }
                        )
                    }
                    emitToast(tr.toastSyncFailed(res.message))
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Optional Google Auth, Leaderboard & Family Sharing (R4)
    // ---------------------------------------------------------------------

    fun toggleActiveBakeShareWithFamily(shared: Boolean) {
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            persistSessionChange(activeId) { b ->
                b.copy(shareWithFamily = shared)
            }
            if (state.value.isSignedIn && state.value.familyState != null) {
                syncBakeInternal(activeId, showToast = false)
            }
        }
    }

    fun signInWithGoogleIdToken(
        idToken: String,
        displayName: String? = null,
        leaderboardOptIn: Boolean? = null
    ) {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        viewModelScope.launch {
            _authBusy.value = true
            try {
                handleAuthResult(
                    baseUrl = current.serverBaseUrl,
                    tr = tr,
                    result = syncRepository.signInWithGoogle(
                        baseUrl = current.serverBaseUrl,
                        idToken = idToken,
                        displayName = displayName,
                        leaderboardOptIn = leaderboardOptIn
                    )
                )
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun signInDevMock(displayName: String, email: String = "") {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val cleanName = displayName.trim().ifEmpty { "Crumb Baker" }
        val cleanEmail = email.trim().ifEmpty { null }
        viewModelScope.launch {
            _authBusy.value = true
            try {
                handleAuthResult(
                    baseUrl = current.serverBaseUrl,
                    tr = tr,
                    result = syncRepository.signInLocal(
                        baseUrl = current.serverBaseUrl,
                        displayName = cleanName,
                        email = cleanEmail
                    )
                )
            } finally {
                _authBusy.value = false
            }
        }
    }

    private suspend fun handleAuthResult(
        baseUrl: String,
        tr: AppStrings,
        result: BakeSyncResult<AuthSessionResponse>
    ) {
        when (result) {
            is BakeSyncResult.Success -> {
                val session = result.data
                val familyRes = syncRepository.fetchCurrentFamily(baseUrl, session.token)
                val resolvedFamily = (familyRes as? BakeSyncResult.Success)?.data
                dataStore.updateState { s ->
                    s.copy(
                        authToken = session.token,
                        authUser = session.user,
                        familyState = resolvedFamily
                    )
                }
                emitToast(tr.v4.toastSignedIn(session.user.displayName.ifBlank { session.user.email }))
                loadLeaderboard(_leaderboardPeriod.value)
                if (resolvedFamily != null) {
                    refreshFamilyBakes(silent = true)
                }
            }
            is BakeSyncResult.Failure -> {
                emitToast(tr.v4.toastAuthFailed(result.message))
            }
        }
    }

    fun signOut() {
        val current = state.value
        val tr = Strings.forLang(current.lang)
        val token = current.authToken
        viewModelScope.launch {
            _authBusy.value = true
            try {
                if (!token.isNullOrBlank()) {
                    syncRepository.logout(current.serverBaseUrl, token)
                }
                dataStore.updateState { s ->
                    s.copy(
                        authToken = null,
                        authUser = null,
                        familyState = null
                    )
                }
                _familyBakesState.value = FamilyBakesUiState.Idle
                emitToast(tr.v4.toastSignedOut)
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun updateProfile(displayName: String?, leaderboardOptIn: Boolean?) {
        val current = state.value
        val token = current.authToken ?: return
        val tr = Strings.forLang(current.lang)
        viewModelScope.launch {
            _authBusy.value = true
            try {
                when (
                    val res = syncRepository.updateMe(
                        baseUrl = current.serverBaseUrl,
                        authToken = token,
                        displayName = displayName,
                        leaderboardOptIn = leaderboardOptIn
                    )
                ) {
                    is BakeSyncResult.Success -> {
                        dataStore.updateState { s -> s.copy(authUser = res.data) }
                        loadLeaderboard(_leaderboardPeriod.value)
                    }
                    is BakeSyncResult.Failure -> {
                        emitToast(tr.v4.toastAuthFailed(res.message))
                    }
                }
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun loadLeaderboard(period: String = _leaderboardPeriod.value) {
        val safePeriod = when (period.lowercase()) {
            "7d", "30d", "all" -> period.lowercase()
            else -> "all"
        }
        _leaderboardPeriod.value = safePeriod
        val current = state.value
        viewModelScope.launch {
            _leaderboardState.value = LeaderboardUiState.Loading
            when (
                val res = syncRepository.fetchLeaderboard(
                    baseUrl = current.serverBaseUrl,
                    period = safePeriod,
                    authToken = current.authToken
                )
            ) {
                is BakeSyncResult.Success -> {
                    _leaderboardState.value = LeaderboardUiState.Loaded(res.data)
                }
                is BakeSyncResult.Failure -> {
                    _leaderboardState.value = LeaderboardUiState.Error(res.message)
                }
            }
        }
    }

    fun loadUserStats(userUuid: String) {
        val current = state.value
        viewModelScope.launch {
            _inspectedUserStatsState.value = InspectedUserStatsUiState.Loading
            when (
                val res = syncRepository.fetchUserStats(
                    baseUrl = current.serverBaseUrl,
                    userUuid = userUuid,
                    authToken = current.authToken
                )
            ) {
                is BakeSyncResult.Success -> {
                    _inspectedUserStatsState.value = InspectedUserStatsUiState.Loaded(res.data)
                }
                is BakeSyncResult.Failure -> {
                    _inspectedUserStatsState.value = InspectedUserStatsUiState.Error(
                        message = res.message,
                        isPrivate = res.httpStatus == 403
                    )
                }
            }
        }
    }

    fun clearInspectedUserStats() {
        _inspectedUserStatsState.value = InspectedUserStatsUiState.Idle
    }

    fun createFamily(name: String) {
        val current = state.value
        val token = current.authToken ?: return
        val tr = Strings.forLang(current.lang)
        val cleanName = name.trim().ifEmpty { "Kitchen" }
        viewModelScope.launch {
            _familyActionBusy.value = true
            try {
                when (val res = syncRepository.createFamily(current.serverBaseUrl, token, cleanName)) {
                    is BakeSyncResult.Success -> {
                        val fam = res.data
                        dataStore.updateState { s ->
                            s.copy(
                                familyState = fam,
                                authUser = s.authUser?.copy(familyId = fam.id, familyName = fam.name)
                            )
                        }
                        emitToast(tr.v4.toastFamilyCreated(fam.name))
                        refreshFamilyBakes(silent = true)
                    }
                    is BakeSyncResult.Failure -> {
                        emitToast(tr.v4.toastFamilyError(res.message))
                    }
                }
            } finally {
                _familyActionBusy.value = false
            }
        }
    }

    fun joinFamily(inviteCode: String) {
        val current = state.value
        val token = current.authToken ?: return
        val tr = Strings.forLang(current.lang)
        val cleanCode = inviteCode.trim().uppercase()
        if (cleanCode.isEmpty()) return
        viewModelScope.launch {
            _familyActionBusy.value = true
            try {
                when (val res = syncRepository.joinFamily(current.serverBaseUrl, token, cleanCode)) {
                    is BakeSyncResult.Success -> {
                        val fam = res.data
                        dataStore.updateState { s ->
                            s.copy(
                                familyState = fam,
                                authUser = s.authUser?.copy(familyId = fam.id, familyName = fam.name)
                            )
                        }
                        emitToast(tr.v4.toastFamilyJoined(fam.name))
                        refreshFamilyBakes(silent = true)
                    }
                    is BakeSyncResult.Failure -> {
                        emitToast(tr.v4.toastFamilyError(res.message))
                    }
                }
            } finally {
                _familyActionBusy.value = false
            }
        }
    }

    fun leaveFamily() {
        val current = state.value
        val token = current.authToken ?: return
        val tr = Strings.forLang(current.lang)
        viewModelScope.launch {
            _familyActionBusy.value = true
            try {
                when (val res = syncRepository.leaveFamily(current.serverBaseUrl, token)) {
                    is BakeSyncResult.Success -> {
                        dataStore.updateState { s ->
                            s.copy(
                                familyState = null,
                                authUser = s.authUser?.copy(familyId = null, familyName = null)
                            )
                        }
                        _familyBakesState.value = FamilyBakesUiState.Idle
                        emitToast(tr.v4.toastFamilyLeft)
                    }
                    is BakeSyncResult.Failure -> {
                        emitToast(tr.v4.toastFamilyError(res.message))
                    }
                }
            } finally {
                _familyActionBusy.value = false
            }
        }
    }

    fun refreshFamilyBakes(silent: Boolean = false) {
        val current = state.value
        val token = current.authToken ?: return
        if (current.familyState == null) return
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            if (!silent && _familyBakesState.value !is FamilyBakesUiState.Loaded) {
                _familyBakesState.value = FamilyBakesUiState.Loading
            }
            when (val res = syncRepository.fetchFamilyBakes(current.serverBaseUrl, token)) {
                is BakeSyncResult.Success -> {
                    _familyBakesState.value = FamilyBakesUiState.Loaded(res.data)
                    mergeRemoteRecordsIntoLocal(res.data.bakes, force = false, nowMs = now)
                }
                is BakeSyncResult.Failure -> {
                    if (!silent || _familyBakesState.value !is FamilyBakesUiState.Loaded) {
                        _familyBakesState.value = FamilyBakesUiState.Error(res.message)
                    }
                }
            }
        }
    }

    fun performFamilyAction(
        bakeUuid: String,
        request: FamilyBakeActionRequest
    ) {
        val current = state.value
        val token = current.authToken ?: return
        val tr = Strings.forLang(current.lang)
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            _familyActionBusy.value = true
            try {
                when (
                    val res = syncRepository.performFamilyBakeAction(
                        baseUrl = current.serverBaseUrl,
                        authToken = token,
                        bakeUuid = bakeUuid,
                        request = request
                    )
                ) {
                    is BakeSyncResult.Success -> {
                        val updatedRecords = buildList {
                            add(res.data.bake)
                            res.data.parentBake?.let { add(it) }
                        }
                        mergeRemoteRecordsIntoLocal(updatedRecords, force = true, nowMs = now)
                        refreshFamilyBakes(silent = true)
                    }
                    is BakeSyncResult.Failure -> {
                        val conflictBake = res.conflictBake
                        if (res.httpStatus == 409 && conflictBake != null) {
                            mergeRemoteRecordsIntoLocal(listOf(conflictBake), force = true, nowMs = now)
                            refreshFamilyBakes(silent = true)
                            emitToast(tr.v4.familyConflictResolved)
                        } else {
                            emitToast(tr.v4.toastFamilyError(res.message))
                        }
                    }
                }
            } finally {
                _familyActionBusy.value = false
            }
        }
    }

    private suspend fun mergeRemoteRecordsIntoLocal(
        records: List<PersistedBakeRecord>,
        force: Boolean,
        nowMs: Long
    ) {
        if (records.isEmpty()) return
        val byUuid = records.associateBy { it.bakeUuid }
        val changedBakes = mutableListOf<BakeSession>()
        val updatedState = dataStore.updateState { s ->
            var anyChanged = false
            val updatedBakes = s.safeBakes.map { local ->
                val remote = byUuid[local.serverUuid] ?: return@map local
                val merged = BakeSessionTransitions.mergeRemoteBakeSession(local, remote, force = force)
                if (merged != local) {
                    anyChanged = true
                    changedBakes += merged
                }
                merged
            }
            if (anyChanged) s.copy(bakes = updatedBakes) else s
        }
        if (changedBakes.isNotEmpty()) {
            for (b in changedBakes) {
                alarmScheduler.scheduleAlarmsForBake(b, nowMs)
            }
            syncOngoingBakeNotification(updatedState, nowMs)
        }
    }

    private suspend fun ensureBakeServerUuid(bakeId: String): Pair<SourdoughState, BakeSession?> {
        val current = dataStore.getCurrentState()
        val existing = current.findBake(bakeId) ?: return current to null
        if (existing.serverUuid.isNotBlank()) return current to existing
        val generated = UUID.randomUUID().toString()
        val updated = dataStore.updateState { s ->
            s.updateBake(bakeId) { b ->
                if (b.serverUuid.isNotBlank()) b else b.copy(serverUuid = generated)
            }
        }
        return updated to updated.findBake(bakeId)
    }

    private suspend fun ensureAllBakesServerUuid(): SourdoughState {
        val current = dataStore.getCurrentState()
        if (current.safeBakes.all { it.serverUuid.isNotBlank() }) return current
        return dataStore.updateState { s ->
            s.copy(
                bakes = s.safeBakes.map { b ->
                    if (b.serverUuid.isNotBlank()) b else b.copy(serverUuid = UUID.randomUUID().toString())
                }
            )
        }
    }

    private suspend fun syncBakeInternal(bakeId: String, showToast: Boolean) {
        val (ensuredState, bake) = ensureBakeServerUuid(bakeId)
        if (bake == null) return
        val tr = Strings.forLang(ensuredState.lang)
        val nowMs = System.currentTimeMillis()

        dataStore.updateState { s ->
            s.updateBake(bakeId) { b ->
                b.copy(syncStatus = BakeSyncStatus.SYNCING, lastSyncError = null)
            }
        }

        val outcome = BakeSessionTransitions.syncSingleBakeAndPhoto(
            bake = bake,
            baseUrl = ensuredState.serverBaseUrl,
            lang = ensuredState.lang,
            nowMs = nowMs,
            syncRepository = syncRepository,
            readPhotoBytes = PhotoStorageHelper::readPhotoBytes,
            missingFileError = tr.extras.photoUploadFailed,
            authToken = ensuredState.authToken
        )

        persistSessionChange(bakeId) { b ->
            b.copy(
                photoSynced = outcome.photoSynced,
                syncStatus = outcome.syncStatus,
                lastSyncError = outcome.lastSyncError,
                version = outcome.syncedVersion ?: b.version
            )
        }

        if (showToast) {
            if (outcome.syncStatus == BakeSyncStatus.SYNCED) {
                emitToast(tr.toastSyncSuccess(1))
            } else {
                emitToast(tr.toastSyncFailed(outcome.lastSyncError ?: tr.extras.photoUploadFailed))
            }
        }
    }

    private fun syncIfSharedWithFamily(state: SourdoughState, bake: BakeSession?) {
        if (state.isSignedIn && state.familyState != null && bake != null && bake.shareWithFamily) {
            viewModelScope.launch {
                syncBakeInternal(bake.id, showToast = false)
            }
        }
    }

    private fun syncOngoingBakeNotification(
        state: SourdoughState,
        nowMs: Long = System.currentTimeMillis()
    ) {
        NotificationHelper.updateOngoingBakeNotification(
            app,
            buildOngoingBakeSummary(state, nowMs)
        )
    }

    fun notifyAlreadyZero() {
        val tr = Strings.forLang(state.value.lang)
        emitToast(tr.toastAlreadyZero)
    }

    private fun emitToast(message: String) {
        _toastMessages.tryEmit(message)
    }

    private companion object {
        const val BULK_AUTO_TEMP_REFRESH_INTERVAL_MS = 15 * 60_000L
    }
}
