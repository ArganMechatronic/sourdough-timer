package com.sourdough.timer.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.alarm.buildOngoingBakeSummary
import com.sourdough.timer.data.AmbientTempResult
import com.sourdough.timer.data.AmbientTemperatureRepository
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BULK_FOLD_COUNT
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.BakeStatsResponse
import com.sourdough.timer.data.BakeSyncFormatter
import com.sourdough.timer.data.BakeSyncRepository
import com.sourdough.timer.data.BakeSyncResult
import com.sourdough.timer.data.BakeSyncStatus
import com.sourdough.timer.data.FlourAdjustTarget
import com.sourdough.timer.data.FlourMixConfig
import com.sourdough.timer.data.FlourMixPreset
import com.sourdough.timer.data.IngredientSkus
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.PersistedBakeRecord
import com.sourdough.timer.data.ScalingCalculator
import com.sourdough.timer.data.SeedAddition
import com.sourdough.timer.data.SeedType
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.ThemeMode
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.activeStageDurationMs
import com.sourdough.timer.data.resolveAlarmTarget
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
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

internal data class PhotoSyncOutcome(
    val photoSynced: Boolean,
    val syncStatus: BakeSyncStatus,
    val lastSyncError: String?
)

internal object BakeSessionTransitions {

    fun toBulkFermentation(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.PREPARATION) return bake
        val autolyseElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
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
        val stageElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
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
        val stageElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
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
     * [BakeStage.BAKING] session so the remaining `loafCount - 1` loaves stay live on the
     * fridge chronometer and each loaf records its own cold-proof duration, oven timer,
     * cooling timer, and photo in SQLite without double-counting flour weight.
     */
    fun splitOneLoafToBaking(
        state: SourdoughState,
        bakeId: String,
        nowMs: Long
    ): SourdoughState? {
        val list = state.safeBakes
        if (list.size >= BakeSession.MAX_CONCURRENT_BAKES) return null
        val source = list.firstOrNull { it.id == bakeId } ?: return null
        if (source.bakeStage != BakeStage.COLD_PROOF || source.loafCount <= 1) return null

        val singleFlour = ScalingCalculator.clampFlourGrams(
            (source.flourGrams.toDouble() / source.loafCount).roundToInt()
        )
        val remainingFlour = ScalingCalculator.clampFlourGrams(
            (source.flourGrams - singleFlour).coerceAtLeast(ScalingCalculator.MIN_FLOUR_GRAMS)
        )
        val remainingLoaves = (source.loafCount - 1).coerceAtLeast(1)

        val fridgeElapsed = source.fridgeElapsedMs(nowMs)
        val coldProofMin = (fridgeElapsed / 60_000L).toInt().coerceAtLeast(0)
        val nextSlot = BakeSession.allocateNextSlot(list)
        val childId = "bake-${UUID.randomUUID()}"

        val updatedSource = source.copy(
            flourGrams = remainingFlour,
            loafCount = remainingLoaves
        )

        val childLoaf = BakeSession(
            id = childId,
            slot = nextSlot,
            name = source.name.trim(),
            createdAtMs = nowMs,
            flourGrams = singleFlour,
            loafCount = 1,
            bakeStage = BakeStage.BAKING,
            ovenPhase = OvenPhase.CLOSED,
            fridgeStartTimestamp = null,
            accumulatedPrepMs = source.accumulatedPrepMs + fridgeElapsed,
            checkedIngredients = source.checkedIngredients,
            status = TimerStatus.IDLE,
            startTimestamp = null,
            pausedElapsedMs = 0L,
            checkedIds = emptySet(),
            triggeredIds = emptySet(),
            activeAlertId = null,
            serverUuid = UUID.randomUUID().toString(),
            syncStatus = BakeSyncStatus.IDLE,
            lastSyncError = null,
            flourMix = source.flourMix,
            localPhotoPath = null,
            photoSynced = false,
            completedFoldCount = source.completedFoldCount,
            autolyseActualMinutes = source.autolyseActualMinutes,
            bulkActualMinutes = source.bulkActualMinutes,
            coldProofActualMinutes = coldProofMin,
            bakeActualMinutes = 0,
            coolingActualMinutes = 0,
            ambientTempC = source.ambientTempC
        )

        val updatedList = list.map { if (it.id == source.id) updatedSource else it } + childLoaf
        return state.copy(
            bakes = updatedList,
            activeBakeId = childId
        )
    }

    fun toCooling(bake: BakeSession, nowMs: Long): BakeSession {
        if (bake.bakeStage != BakeStage.BAKING) return bake
        val bakeElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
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
            bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
        } else {
            0L
        }
        val bakeMin = if (bake.bakeStage == BakeStage.BAKING) {
            (stageElapsed / 60_000L).toInt().coerceAtLeast(0)
        } else {
            bake.bakeActualMinutes
        }
        val coolingMin = if (bake.bakeStage == BakeStage.COMPLETED) {
            val coolingElapsed = bake.currentStageElapsedMs(nowMs).coerceIn(0L, bake.currentStageDurationMs())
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
            pausedElapsedMs = bake.currentStageDurationMs(),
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
        val currentTimings = bake.currentTimings()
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

    private fun persistedRecordToBakeSession(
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
            )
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

    suspend fun syncBakePhotoIfNeeded(
        bake: BakeSession,
        baseUrl: String,
        syncRepository: BakeSyncRepository,
        readPhotoBytes: suspend (String) -> ByteArray?,
        missingFileError: String
    ): PhotoSyncOutcome {
        val photoPath = bake.localPhotoPath?.takeIf { it.isNotBlank() }
        if (photoPath == null || bake.photoSynced) {
            return PhotoSyncOutcome(
                photoSynced = bake.photoSynced,
                syncStatus = BakeSyncStatus.SYNCED,
                lastSyncError = null
            )
        }
        val bytes = readPhotoBytes(photoPath)
        if (bytes == null || bytes.isEmpty()) {
            return PhotoSyncOutcome(
                photoSynced = false,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = missingFileError
            )
        }
        return when (
            val photoRes = syncRepository.uploadBakePhoto(
                baseUrl = baseUrl,
                bakeUuid = bake.serverUuid,
                photoBytes = bytes,
                mimeType = "image/jpeg",
                caption = bake.name
            )
        ) {
            is BakeSyncResult.Success -> PhotoSyncOutcome(
                photoSynced = true,
                syncStatus = BakeSyncStatus.SYNCED,
                lastSyncError = null
            )
            is BakeSyncResult.Failure -> PhotoSyncOutcome(
                photoSynced = false,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = photoRes.message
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
        missingFileError: String
    ): PhotoSyncOutcome {
        val payload = BakeSyncFormatter.buildBakeRecord(bake, lang, nowMs)
        return when (val res = syncRepository.upsertBake(baseUrl, payload)) {
            is BakeSyncResult.Success -> syncBakePhotoIfNeeded(
                bake = bake,
                baseUrl = baseUrl,
                syncRepository = syncRepository,
                readPhotoBytes = readPhotoBytes,
                missingFileError = missingFileError
            )
            is BakeSyncResult.Failure -> PhotoSyncOutcome(
                photoSynced = bake.photoSynced,
                syncStatus = BakeSyncStatus.FAILED,
                lastSyncError = res.message
            )
        }
    }
}

class SourdoughViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SourdoughApp
    private val dataStore = app.dataStore
    private val alarmScheduler = app.alarmScheduler
    private val syncRepository = app.bakeSyncRepository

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

    private var pendingCameraFile: File? = null

    init {
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowMs.value = now
                checkForegroundTriggers(now)
                delay(500L)
            }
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
            val timings = bake.currentTimings()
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
                val target = resolveAlarmTarget(overtimeId, updatedBake) ?: return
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
                    val target = resolveAlarmTarget(targetId, updatedBake) ?: return
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.BULK_FERMENTATION -> {
                val steps = bake.scaledBulkSteps()
                val stageDurationMs = bake.currentTimings().bulkDurationMs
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
                val stageDurationMs = activeStageDurationMs(bake)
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
                    val target = resolveAlarmTarget(targetId, updatedBake) ?: return
                    val scheduledAt = (updatedBake.startTimestamp ?: now) + stageDurationMs
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.BAKING -> {
                val timings = bake.currentTimings()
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
                    val target = resolveAlarmTarget(latestTargetId, updatedBake) ?: return
                    val scheduledAt =
                        (updatedBake.startTimestamp ?: now) + timings.ovenPhaseEndOffsetMs(latestPhase)
                    fireAlarmForTarget(target, scheduledAt, updated, updatedBake)
                }
                syncOngoingBakeNotification(updated, now)
            }

            BakeStage.COMPLETED -> {
                val stageDurationMs = activeStageDurationMs(bake)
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
                    val target = resolveAlarmTarget(targetId, updatedBake) ?: return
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

    fun setAmbientTempC(tempC: Double) {
        if (state.value.isScalingLocked()) return
        val clamped = ScalingCalculator.clampAmbientTempC(tempC)
        val activeId = state.value.activeBake.id
        viewModelScope.launch {
            persistSessionChange(activeId) { b ->
                if (b.isScalingLocked()) return@persistSessionChange b
                b.copy(ambientTempC = clamped)
            }
        }
    }

    fun adjustAmbientTempC(deltaC: Double) {
        setAmbientTempC(state.value.ambientTempC + deltaC)
    }

    fun detectAmbientTemp(onRequestLocationPermission: () -> Unit) {
        if (state.value.isScalingLocked() || _isDetectingTemp.value) return
        val activeId = state.value.activeBake.id
        val tr = Strings.forLang(state.value.lang)
        viewModelScope.launch {
            _isDetectingTemp.value = true
            try {
                when (val result = AmbientTemperatureRepository.detectTemperature(app)) {
                    is AmbientTempResult.SensorReading -> {
                        persistSessionChange(activeId) { b ->
                            if (b.isScalingLocked()) return@persistSessionChange b
                            b.copy(ambientTempC = result.tempC)
                        }
                        emitToast(tr.extras.toastTempFromSensor(formatTempC(result.tempC)))
                    }
                    is AmbientTempResult.WeatherReading -> {
                        persistSessionChange(activeId) { b ->
                            if (b.isScalingLocked()) return@persistSessionChange b
                            b.copy(ambientTempC = result.estimatedKitchenTempC)
                        }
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
        val stageDurationMs = activeBake.currentStageDurationMs()

        when (activeBake.status) {
            TimerStatus.IDLE -> {
                viewModelScope.launch {
                    val updated = dataStore.updateState { s ->
                        s.updateBake(activeBake.id) { b ->
                            b.copy(
                                status = TimerStatus.RUNNING,
                                startTimestamp = now,
                                pausedElapsedMs = 0L
                            )
                        }
                    }
                    val updatedBake = updated.findBake(activeBake.id) ?: return@launch
                    alarmScheduler.scheduleAlarmsForBake(updatedBake, now)
                    syncOngoingBakeNotification(updated, now)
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
            if (spawnedId != null) {
                syncOngoingBakeNotification(updated, now)
                emitToast(tr.extras.toastLoafSplitToOven(remainingAfterSplit))
                launch { syncBakeInternal(spawnedId!!, showToast = false) }
            } else {
                emitToast(tr.toastMaxBakes)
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
                alarmScheduler.scheduleAlarmsForBake(updatedBake)
            }
            syncOngoingBakeNotification(updated)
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
            syncOngoingBakeNotification(updated)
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
            dataStore.updateState { s ->
                s.updateBake(alertingBake.id) { b ->
                    b.copy(activeAlertId = null)
                }
            }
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
        alarmScheduler.cancelBakeAlarms(activeBake.slot)
        if (activeBake.activeAlertId != null) {
            AlarmPlaybackService.stop(app)
        }
        viewModelScope.launch {
            val updated = dataStore.updateState { s -> s.afterReset() }
            if (!oldPhotoPath.isNullOrBlank()) {
                launch(Dispatchers.IO) { PhotoStorageHelper.deletePhotoFile(oldPhotoPath) }
            }
            syncOngoingBakeNotification(updated)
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
        val baseUrl = state.value.serverBaseUrl
        viewModelScope.launch {
            _statsState.value = StatsUiState.Loading
            when (val res = syncRepository.fetchStats(baseUrl, limit)) {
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

    suspend fun fetchBakePhotoBytes(pathOrUrl: String): BakeSyncResult<ByteArray> =
        syncRepository.fetchBakePhotoBytes(state.value.serverBaseUrl, pathOrUrl)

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
            when (val res = syncRepository.listBakes(url)) {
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
            when (val res = syncRepository.syncBakes(ensuredState.serverBaseUrl, payloads)) {
                is BakeSyncResult.Success -> {
                    val outcomesById = LinkedHashMap<String, PhotoSyncOutcome>()
                    for (b in bakes) {
                        outcomesById[b.id] = BakeSessionTransitions.syncBakePhotoIfNeeded(
                            bake = b,
                            baseUrl = ensuredState.serverBaseUrl,
                            syncRepository = syncRepository,
                            readPhotoBytes = PhotoStorageHelper::readPhotoBytes,
                            missingFileError = tr.extras.photoUploadFailed
                        )
                    }
                    dataStore.updateState { s ->
                        s.copy(
                            bakes = s.safeBakes.map { b ->
                                val outcome = outcomesById[b.id] ?: return@map b
                                b.copy(
                                    photoSynced = outcome.photoSynced,
                                    syncStatus = outcome.syncStatus,
                                    lastSyncError = outcome.lastSyncError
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
            missingFileError = tr.extras.photoUploadFailed
        )

        persistSessionChange(bakeId) { b ->
            b.copy(
                photoSynced = outcome.photoSynced,
                syncStatus = outcome.syncStatus,
                lastSyncError = outcome.lastSyncError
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
}
