package com.sourdough.timer.data

import java.util.UUID

data class TempSample(
    val elapsedMs: Long,
    val tempC: Double
)

data class HourlyTempForecast(
    val epochMs: Long,
    val kitchenTempC: Double
)

data class BakeSession(
    val id: String = DEFAULT_BAKE_ID,
    val slot: Int = 0,
    val name: String = "",
    val createdAtMs: Long = 0L,
    val flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
    val loafCount: Int = ScalingCalculator.DEFAULT_LOAF_COUNT,
    val bakeStage: BakeStage = BakeStage.PREPARATION,
    val ovenPhase: OvenPhase = OvenPhase.CLOSED,
    val fridgeStartTimestamp: Long? = null,
    val accumulatedPrepMs: Long = 0L,
    val checkedIngredients: Set<String> = emptySet(),
    val status: TimerStatus = TimerStatus.IDLE,
    val startTimestamp: Long? = null,
    val pausedElapsedMs: Long = 0L,
    val checkedIds: Set<Int> = emptySet(),
    val triggeredIds: Set<Int> = emptySet(),
    val activeAlertId: Int? = null,
    val serverUuid: String = "",
    val syncStatus: BakeSyncStatus = BakeSyncStatus.IDLE,
    val lastSyncError: String? = null,
    val flourMix: FlourMixConfig = FlourMixConfig.DEFAULT,
    val localPhotoPath: String? = null,
    val photoSynced: Boolean = false,
    val completedFoldCount: Int = 0,
    val autolyseActualMinutes: Int = 0,
    val bulkActualMinutes: Int = 0,
    val coldProofActualMinutes: Int = 0,
    val bakeActualMinutes: Int = 0,
    val coolingActualMinutes: Int = 0,
    val ambientTempC: Double = ScalingCalculator.DEFAULT_AMBIENT_TEMP_C,
    val ovenClosedDeltaMin: Int = 0,
    val ovenOpenDeltaMin: Int = 0,
    val ovenUpsideDownDeltaMin: Int = 0,
    val parentBakeUuid: String? = null,
    val batchUuid: String = "",
    val version: Int = 1,
    val shareWithFamily: Boolean = true,
    val lastUpdatedByName: String = "",
    val tempSamples: List<TempSample> = emptyList(),
    val forecastPoints: List<HourlyTempForecast> = emptyList()
) {
    val scale: Int get() = if (loafCount >= 2) 2 else 1

    fun displayName(lang: AppLanguage, fallbackIndex: Int = slot + 1): String {
        val trimmed = name.trim()
        if (trimmed.isNotEmpty()) return trimmed
        return if (lang == AppLanguage.FR) "Pain #$fallbackIndex" else "Bake #$fallbackIndex"
    }

    fun elapsedMs(nowMs: Long): Long = when (status) {
        TimerStatus.IDLE -> 0L
        TimerStatus.PAUSED -> pausedElapsedMs.coerceIn(0L, TOTAL_MS)
        TimerStatus.FINISHED -> TOTAL_MS
        TimerStatus.RUNNING -> {
            val start = startTimestamp ?: return 0L
            (nowMs - start).coerceAtLeast(0L)
        }
    }

    fun effectiveStartTimestamp(nowMs: Long): Long = when {
        status == TimerStatus.RUNNING && startTimestamp != null -> startTimestamp
        status == TimerStatus.PAUSED -> nowMs - pausedElapsedMs
        status == TimerStatus.FINISHED && startTimestamp != null -> startTimestamp
        else -> nowMs
    }

    fun nextPendingStep(nowMs: Long): FermentationStep? {
        val elapsed = elapsedMs(nowMs)
        return FERMENTATION_STEPS.firstOrNull { elapsed < it.offsetMs }
    }

    fun afterReset(nowMs: Long = System.currentTimeMillis()): BakeSession = copy(
        name = "",
        createdAtMs = nowMs,
        bakeStage = BakeStage.PREPARATION,
        ovenPhase = OvenPhase.CLOSED,
        fridgeStartTimestamp = null,
        accumulatedPrepMs = 0L,
        checkedIngredients = emptySet(),
        status = TimerStatus.IDLE,
        startTimestamp = null,
        pausedElapsedMs = 0L,
        checkedIds = emptySet(),
        triggeredIds = emptySet(),
        activeAlertId = null,
        serverUuid = UUID.randomUUID().toString(),
        syncStatus = BakeSyncStatus.IDLE,
        lastSyncError = null,
        localPhotoPath = null,
        photoSynced = false,
        completedFoldCount = 0,
        autolyseActualMinutes = 0,
        bulkActualMinutes = 0,
        coldProofActualMinutes = 0,
        bakeActualMinutes = 0,
        coolingActualMinutes = 0,
        ovenClosedDeltaMin = 0,
        ovenOpenDeltaMin = 0,
        ovenUpsideDownDeltaMin = 0,
        parentBakeUuid = null,
        batchUuid = "",
        version = 1,
        lastUpdatedByName = "",
        tempSamples = emptyList(),
        forecastPoints = emptyList()
    )

    fun dynamicBulkProjection(nowMs: Long): DynamicBulkProjection {
        val stageElapsed = if (bakeStage == BakeStage.BULK_FERMENTATION) {
            when (status) {
                TimerStatus.IDLE -> 0L
                TimerStatus.PAUSED -> pausedElapsedMs.coerceAtLeast(0L)
                TimerStatus.FINISHED -> {
                    if (pausedElapsedMs > 0L) pausedElapsedMs else Long.MAX_VALUE / 2
                }
                TimerStatus.RUNNING -> {
                    val start = startTimestamp ?: 0L
                    if (start > 0L) (nowMs - start).coerceAtLeast(0L) else 0L
                }
            }
        } else {
            0L
        }
        return ScalingCalculator.projectDynamicBulk(
            flourGrams = flourGrams,
            loafCount = loafCount,
            currentTempC = ambientTempC,
            flourMix = flourMix,
            tempSamples = tempSamples,
            forecastPoints = forecastPoints,
            elapsedMs = stageElapsed,
            nowMs = nowMs,
            checkedIds = checkedIds,
            triggeredIds = triggeredIds
        )
    }

    fun currentTimings(nowMs: Long): ScaledTimings {
        if (tempSamples.isEmpty() && forecastPoints.isEmpty()) {
            return ScalingCalculator.timings(
                flourGrams = flourGrams,
                loafCount = loafCount,
                ambientTempC = ambientTempC,
                flourMix = flourMix,
                ovenClosedDeltaMin = ovenClosedDeltaMin,
                ovenOpenDeltaMin = ovenOpenDeltaMin,
                ovenUpsideDownDeltaMin = ovenUpsideDownDeltaMin
            )
        }
        val projection = dynamicBulkProjection(nowMs)
        return ScalingCalculator.timings(
            flourGrams = flourGrams,
            loafCount = loafCount,
            ambientTempC = projection.effectiveTempC,
            flourMix = flourMix,
            ovenClosedDeltaMin = ovenClosedDeltaMin,
            ovenOpenDeltaMin = ovenOpenDeltaMin,
            ovenUpsideDownDeltaMin = ovenUpsideDownDeltaMin
        ).copy(bulkMinutes = projection.totalBulkMinutes)
    }

    fun currentTimings(): ScaledTimings = currentTimings(System.currentTimeMillis())

    fun currentIngredients(): ScaledIngredients =
        ScalingCalculator.ingredients(flourGrams, loafCount, flourMix)

    fun scaledBulkSteps(nowMs: Long): List<FermentationStep> {
        if (tempSamples.isEmpty() && forecastPoints.isEmpty()) {
            return ScalingCalculator.scaledBulkSteps(flourGrams, loafCount, ambientTempC, flourMix)
        }
        return dynamicBulkProjection(nowMs).steps
    }

    fun scaledBulkSteps(): List<FermentationStep> = scaledBulkSteps(System.currentTimeMillis())

    fun scaledBulkDurationMs(nowMs: Long): Long = currentTimings(nowMs).bulkDurationMs

    fun currentStageDurationMs(nowMs: Long): Long = activeStageDurationMs(this, nowMs)

    fun currentStageDurationMs(): Long = activeStageDurationMs(this)

    fun fridgeElapsedMs(nowMs: Long): Long {
        val fridgeStart = fridgeStartTimestamp ?: return 0L
        return (nowMs - fridgeStart).coerceAtLeast(0L)
    }

    fun currentStageElapsedMs(nowMs: Long): Long = when (bakeStage) {
        BakeStage.COLD_PROOF -> fridgeElapsedMs(nowMs)
        BakeStage.PREPARATION,
        BakeStage.BULK_FERMENTATION,
        BakeStage.FIRST_SHAPING,
        BakeStage.BAKING,
        BakeStage.COMPLETED -> {
            val durationMs = currentStageDurationMs(nowMs)
            when (status) {
                TimerStatus.IDLE -> 0L
                TimerStatus.PAUSED -> pausedElapsedMs.coerceIn(0L, durationMs)
                TimerStatus.FINISHED -> durationMs
                TimerStatus.RUNNING -> {
                    val start = startTimestamp ?: return 0L
                    (nowMs - start).coerceAtLeast(0L)
                }
            }
        }
    }

    fun nextPendingScaledStep(nowMs: Long): FermentationStep? {
        if (bakeStage != BakeStage.BULK_FERMENTATION) return null
        val elapsed = currentStageElapsedMs(nowMs)
        return scaledBulkSteps(nowMs).firstOrNull { elapsed < it.offsetMs }
    }

    fun totalBakePrepMs(nowMs: Long): Long = when (bakeStage) {
        BakeStage.COMPLETED -> accumulatedPrepMs
        BakeStage.COLD_PROOF -> accumulatedPrepMs + fridgeElapsedMs(nowMs)
        BakeStage.PREPARATION, BakeStage.BULK_FERMENTATION, BakeStage.FIRST_SHAPING, BakeStage.BAKING ->
            accumulatedPrepMs + currentStageElapsedMs(nowMs).coerceAtMost(currentStageDurationMs(nowMs))
    }

    fun isScalingLocked(): Boolean =
        status != TimerStatus.IDLE ||
            (bakeStage != BakeStage.PREPARATION && bakeStage != BakeStage.BULK_FERMENTATION)

    fun isInProgress(): Boolean = when (bakeStage) {
        BakeStage.COLD_PROOF -> true
        BakeStage.PREPARATION, BakeStage.BULK_FERMENTATION, BakeStage.FIRST_SHAPING, BakeStage.COMPLETED ->
            status == TimerStatus.RUNNING || status == TimerStatus.PAUSED
        BakeStage.BAKING ->
            status == TimerStatus.RUNNING ||
                status == TimerStatus.PAUSED ||
                (status == TimerStatus.FINISHED &&
                    startTimestamp != null &&
                    BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN !in checkedIds)
    }

    fun currentOvenPhase(nowMs: Long): OvenPhase {
        if (bakeStage != BakeStage.BAKING) return ovenPhase
        if (status == TimerStatus.IDLE) return OvenPhase.CLOSED
        val timings = currentTimings(nowMs)
        val elapsed = currentStageElapsedMs(nowMs).coerceIn(0L, timings.totalBakingDurationMs)
        return timings.ovenPhaseAtElapsedMs(elapsed)
    }

    fun ovenOvertimeMs(nowMs: Long): Long {
        if (bakeStage != BakeStage.BAKING || status != TimerStatus.FINISHED) return 0L
        val start = startTimestamp ?: return 0L
        val endMs = start + currentTimings(nowMs).totalBakingDurationMs
        return (nowMs - endMs).coerceAtLeast(0L)
    }

    fun currentOvenTarget(nowMs: Long = System.currentTimeMillis()): BakeAlarmTarget.OvenPhaseTarget {
        val tm = currentTimings(nowMs)
        val phase = currentOvenPhase(nowMs)
        return BakeAlarmTarget.OvenPhaseTarget(
            phase = phase,
            durationMinutes = tm.ovenDurationMinutes(phase),
            tempC = tm.ovenTempC(phase)
        )
    }

    companion object {
        const val DEFAULT_BAKE_ID = "bake-1"
        const val MAX_CONCURRENT_BAKES = 12

        fun requestCodeFor(slot: Int, targetId: Int): Int {
            val safeSlot = slot.coerceAtLeast(0)
            return if (safeSlot == 0) {
                BakeAlarmTarget.REQUEST_CODE_BASE + targetId
            } else {
                10_000 + safeSlot * 100 + targetId
            }
        }

        fun allocateNextSlot(existing: List<BakeSession>): Int {
            val used = existing.map { it.slot }.toSet()
            var candidate = 0
            while (candidate in used) {
                candidate++
            }
            return candidate
        }
    }
}

/**
 * Pure-Kotlin serializer/deserializer for persisting multiple [BakeSession] entries
 * in DataStore without relying on Android-only `org.json` classes (safe in JVM unit tests).
 */
object BakeSessionCodec {

    private const val RECORD_SEP = "\n"
    private const val FIELD_SEP = "\t"
    private const val LIST_SEP = ","

    fun encode(bakes: List<BakeSession>): String {
        return bakes.joinToString(RECORD_SEP) { b ->
            listOf(
                escape(b.id),
                b.slot.toString(),
                escape(b.name),
                b.createdAtMs.toString(),
                ScalingCalculator.clampFlourGrams(b.flourGrams).toString(),
                ScalingCalculator.clampLoafCount(b.loafCount).toString(),
                b.bakeStage.code,
                b.ovenPhase.code,
                (b.fridgeStartTimestamp ?: 0L).toString(),
                b.accumulatedPrepMs.coerceAtLeast(0L).toString(),
                b.checkedIngredients.joinToString(LIST_SEP) { escape(it) },
                b.status.code,
                (b.startTimestamp ?: 0L).toString(),
                b.pausedElapsedMs.coerceAtLeast(0L).toString(),
                b.checkedIds.sorted().joinToString(LIST_SEP),
                b.triggeredIds.sorted().joinToString(LIST_SEP),
                (b.activeAlertId ?: 0).toString(),
                escape(b.serverUuid),
                b.syncStatus.code,
                escape(b.lastSyncError.orEmpty())
            ).joinToString(FIELD_SEP)
        }
    }

    fun decode(raw: String?): List<BakeSession> {
        if (raw.isNullOrBlank()) return emptyList()
        val result = mutableListOf<BakeSession>()
        val seenIds = mutableSetOf<String>()
        for (line in raw.split(RECORD_SEP)) {
            if (line.isBlank()) continue
            val parts = line.split(FIELD_SEP)
            if (parts.size < 17) continue
            val id = unescape(parts[0])
            if (id.isBlank()) continue
            if (!seenIds.add(id)) continue
            val slot = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: result.size
            val name = unescape(parts[2])
            val createdAtMs = parts[3].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val flourGrams = ScalingCalculator.clampFlourGrams(
                parts[4].toIntOrNull() ?: ScalingCalculator.DEFAULT_FLOUR_GRAMS
            )
            val loafCount = ScalingCalculator.clampLoafCount(
                parts[5].toIntOrNull() ?: ScalingCalculator.DEFAULT_LOAF_COUNT
            )
            val stage = BakeStage.fromCode(parts[6])
            val ovenPhase = OvenPhase.fromCode(parts[7])
            val fridgeStart = parts[8].toLongOrNull()?.takeIf { it > 0L }
            val accumPrep = parts[9].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val checkedIngredients = if (parts[10].isBlank()) {
                emptySet()
            } else {
                parts[10].split(LIST_SEP).map { unescape(it) }.filter { it.isNotBlank() }.toSet()
            }
            val status = TimerStatus.fromCode(parts[11])
            val startTs = parts[12].toLongOrNull()?.takeIf { it > 0L }
            val pausedMs = parts[13].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val checkedIds = if (parts[14].isBlank()) {
                emptySet()
            } else {
                parts[14].split(LIST_SEP).mapNotNull { it.toIntOrNull() }.toSet()
            }
            val triggeredIds = if (parts[15].isBlank()) {
                emptySet()
            } else {
                parts[15].split(LIST_SEP).mapNotNull { it.toIntOrNull() }.toSet()
            }
            val activeAlertId = parts[16].toIntOrNull()?.takeIf { it > 0 }
            val serverUuid = if (parts.size > 17) unescape(parts[17]) else ""
            val syncStatus = if (parts.size > 18) BakeSyncStatus.fromCode(parts[18]) else BakeSyncStatus.IDLE
            val lastSyncError = if (parts.size > 19) unescape(parts[19]).takeIf { it.isNotBlank() } else null

            result += BakeSession(
                id = id,
                slot = slot,
                name = name,
                createdAtMs = createdAtMs,
                flourGrams = flourGrams,
                loafCount = loafCount,
                bakeStage = stage,
                ovenPhase = ovenPhase,
                fridgeStartTimestamp = fridgeStart,
                accumulatedPrepMs = accumPrep,
                checkedIngredients = checkedIngredients,
                status = status,
                startTimestamp = startTs,
                pausedElapsedMs = pausedMs,
                checkedIds = checkedIds,
                triggeredIds = triggeredIds,
                activeAlertId = activeAlertId,
                serverUuid = serverUuid,
                syncStatus = syncStatus,
                lastSyncError = lastSyncError
            )
        }
        return result
    }

    private fun escape(value: String): String = value
        .replace("%", "%25")
        .replace("\t", "%09")
        .replace("\n", "%0A")
        .replace("\r", "%0D")
        .replace(",", "%2C")

    private fun unescape(value: String): String = value
        .replace("%2C", ",")
        .replace("%0D", "\r")
        .replace("%0A", "\n")
        .replace("%09", "\t")
        .replace("%25", "%")
}

/**
 * Pure-Kotlin codec storing per-bake v3 extras ([FlourMixConfig], loaf photo metadata,
 * and stage telemetry) under [Keys.BAKE_EXTRAS_ENCODED] so [BakeSessionCodec] preserves
 * its 20-field wire contract.
 */
object BakeExtrasCodec {

    private const val RECORD_SEP = "\n"
    private const val FIELD_SEP = "\t"
    private const val LIST_SEP = ","
    private const val PAIR_SEP = ":"

    private data class DecodedExtras(
        val flourMix: FlourMixConfig,
        val localPhotoPath: String?,
        val photoSynced: Boolean,
        val completedFoldCount: Int,
        val autolyseActualMinutes: Int,
        val bulkActualMinutes: Int,
        val coldProofActualMinutes: Int,
        val bakeActualMinutes: Int,
        val coolingActualMinutes: Int,
        val ambientTempC: Double,
        val ovenClosedDeltaMin: Int,
        val ovenOpenDeltaMin: Int,
        val ovenUpsideDownDeltaMin: Int,
        val parentBakeUuid: String?,
        val batchUuid: String,
        val version: Int,
        val shareWithFamily: Boolean,
        val lastUpdatedByName: String,
        val tempSamples: List<TempSample>,
        val forecastPoints: List<HourlyTempForecast>
    )

    fun encode(bakes: List<BakeSession>): String {
        return bakes.joinToString(RECORD_SEP) { b ->
            val mix = b.flourMix.normalized()
            val seedsEncoded = mix.seeds.joinToString(LIST_SEP) { seed ->
                "${escape(seed.sku)}$PAIR_SEP${seed.bakerPct}"
            }
            val samplesEncoded = b.tempSamples.joinToString(LIST_SEP) { s ->
                "${s.elapsedMs.coerceAtLeast(0L)}$PAIR_SEP${ScalingCalculator.clampAmbientTempC(s.tempC)}"
            }
            val forecastEncoded = b.forecastPoints.joinToString(LIST_SEP) { fp ->
                "${fp.epochMs.coerceAtLeast(0L)}$PAIR_SEP${ScalingCalculator.clampAmbientTempC(fp.kitchenTempC)}"
            }
            listOf(
                escape(b.id),
                escape(mix.presetId),
                mix.whiteWheatPct.toString(),
                mix.wholemealPct.toString(),
                mix.ryePct.toString(),
                mix.hydrationPct.toString(),
                mix.basePresetHydrationPct.toString(),
                if (mix.hydrationCustomized) "1" else "0",
                seedsEncoded,
                escape(b.localPhotoPath.orEmpty()),
                if (b.photoSynced) "1" else "0",
                b.completedFoldCount.coerceAtLeast(0).toString(),
                b.autolyseActualMinutes.coerceAtLeast(0).toString(),
                b.bulkActualMinutes.coerceAtLeast(0).toString(),
                b.coldProofActualMinutes.coerceAtLeast(0).toString(),
                b.bakeActualMinutes.coerceAtLeast(0).toString(),
                b.coolingActualMinutes.coerceAtLeast(0).toString(),
                ScalingCalculator.clampAmbientTempC(b.ambientTempC).toString(),
                b.ovenClosedDeltaMin.toString(),
                b.ovenOpenDeltaMin.toString(),
                b.ovenUpsideDownDeltaMin.toString(),
                escape(b.parentBakeUuid.orEmpty()),
                escape(b.batchUuid),
                b.version.coerceAtLeast(1).toString(),
                if (b.shareWithFamily) "1" else "0",
                escape(b.lastUpdatedByName),
                samplesEncoded,
                forecastEncoded
            ).joinToString(FIELD_SEP)
        }
    }

    fun hydrate(bakes: List<BakeSession>, raw: String?): List<BakeSession> {
        if (raw.isNullOrBlank() || bakes.isEmpty()) return bakes
        val extrasById = decodeMap(raw)
        if (extrasById.isEmpty()) return bakes
        return bakes.map { bake ->
            val extras = extrasById[bake.id] ?: return@map bake
            bake.copy(
                flourMix = extras.flourMix,
                localPhotoPath = extras.localPhotoPath,
                photoSynced = extras.photoSynced,
                completedFoldCount = extras.completedFoldCount,
                autolyseActualMinutes = extras.autolyseActualMinutes,
                bulkActualMinutes = extras.bulkActualMinutes,
                coldProofActualMinutes = extras.coldProofActualMinutes,
                bakeActualMinutes = extras.bakeActualMinutes,
                coolingActualMinutes = extras.coolingActualMinutes,
                ambientTempC = extras.ambientTempC,
                ovenClosedDeltaMin = extras.ovenClosedDeltaMin,
                ovenOpenDeltaMin = extras.ovenOpenDeltaMin,
                ovenUpsideDownDeltaMin = extras.ovenUpsideDownDeltaMin,
                parentBakeUuid = extras.parentBakeUuid,
                batchUuid = extras.batchUuid,
                version = extras.version,
                shareWithFamily = extras.shareWithFamily,
                lastUpdatedByName = extras.lastUpdatedByName,
                tempSamples = extras.tempSamples,
                forecastPoints = extras.forecastPoints
            )
        }
    }

    private fun decodeMap(raw: String): Map<String, DecodedExtras> {
        val result = LinkedHashMap<String, DecodedExtras>()
        for (line in raw.split(RECORD_SEP)) {
            if (line.isBlank()) continue
            val parts = line.split(FIELD_SEP)
            if (parts.size < 17) continue
            val id = unescape(parts[0])
            if (id.isBlank()) continue

            val presetId = unescape(parts[1]).ifBlank { FlourMixPreset.CLASSIC_COUNTRY.id }
            val whitePct = parts[2].toIntOrNull() ?: FlourMixPreset.CLASSIC_COUNTRY.whiteWheatPct
            val wholePct = parts[3].toIntOrNull() ?: FlourMixPreset.CLASSIC_COUNTRY.wholemealPct
            val ryePct = parts[4].toIntOrNull() ?: FlourMixPreset.CLASSIC_COUNTRY.ryePct
            val hydrationPct = parts[5].toDoubleOrNull() ?: FlourMixPreset.CLASSIC_COUNTRY.defaultHydrationPct
            val baseHydrationPct = parts[6].toDoubleOrNull() ?: hydrationPct
            val hydrationCustomized = parts[7] == "1"
            val seeds = if (parts[8].isBlank()) {
                emptyList()
            } else {
                parts[8].split(LIST_SEP).mapNotNull { entry ->
                    val kv = entry.split(PAIR_SEP)
                    if (kv.size != 2) return@mapNotNull null
                    val sku = unescape(kv[0])
                    val pct = kv[1].toIntOrNull() ?: return@mapNotNull null
                    SeedAddition(sku = sku, bakerPct = pct)
                }
            }
            val mix = FlourMixConfig(
                presetId = presetId,
                whiteWheatPct = whitePct,
                wholemealPct = wholePct,
                ryePct = ryePct,
                seeds = seeds,
                hydrationPct = hydrationPct,
                basePresetHydrationPct = baseHydrationPct,
                hydrationCustomized = hydrationCustomized
            ).normalized()

            val localPhotoPath = unescape(parts[9]).takeIf { it.isNotBlank() }
            val photoSynced = parts[10] == "1"
            val completedFoldCount = parts[11].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val autolyseMin = parts[12].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val bulkMin = parts[13].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val coldProofMin = parts[14].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val bakeMin = parts[15].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val coolingMin = parts[16].toIntOrNull()?.coerceAtLeast(0) ?: 0
            val ambientTempC = if (parts.size > 17) {
                ScalingCalculator.clampAmbientTempC(
                    parts[17].toDoubleOrNull() ?: ScalingCalculator.DEFAULT_AMBIENT_TEMP_C
                )
            } else {
                ScalingCalculator.DEFAULT_AMBIENT_TEMP_C
            }
            val ovenClosedDelta = if (parts.size > 18) parts[18].toIntOrNull() ?: 0 else 0
            val ovenOpenDelta = if (parts.size > 19) parts[19].toIntOrNull() ?: 0 else 0
            val ovenUpsideDelta = if (parts.size > 20) parts[20].toIntOrNull() ?: 0 else 0
            val parentBakeUuid = if (parts.size > 21) unescape(parts[21]).takeIf { it.isNotBlank() } else null
            val batchUuid = if (parts.size > 22) unescape(parts[22]) else ""
            val version = if (parts.size > 23) parts[23].toIntOrNull()?.coerceAtLeast(1) ?: 1 else 1
            val shareWithFamily = if (parts.size > 24) parts[24] != "0" else true
            val lastUpdatedByName = if (parts.size > 25) unescape(parts[25]) else ""
            val tempSamples = if (parts.size > 26 && parts[26].isNotBlank()) {
                parts[26].split(LIST_SEP).mapNotNull { entry ->
                    val kv = entry.split(PAIR_SEP)
                    if (kv.size != 2) return@mapNotNull null
                    val elapsed = kv[0].toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null
                    val temp = kv[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
                    TempSample(elapsedMs = elapsed, tempC = ScalingCalculator.clampAmbientTempC(temp))
                }
            } else {
                emptyList()
            }
            val forecastPoints = if (parts.size > 27 && parts[27].isNotBlank()) {
                parts[27].split(LIST_SEP).mapNotNull { entry ->
                    val kv = entry.split(PAIR_SEP)
                    if (kv.size != 2) return@mapNotNull null
                    val epoch = kv[0].toLongOrNull()?.coerceAtLeast(0L) ?: return@mapNotNull null
                    val temp = kv[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
                    HourlyTempForecast(epochMs = epoch, kitchenTempC = ScalingCalculator.clampAmbientTempC(temp))
                }
            } else {
                emptyList()
            }

            result[id] = DecodedExtras(
                flourMix = mix,
                localPhotoPath = localPhotoPath,
                photoSynced = photoSynced,
                completedFoldCount = completedFoldCount,
                autolyseActualMinutes = autolyseMin,
                bulkActualMinutes = bulkMin,
                coldProofActualMinutes = coldProofMin,
                bakeActualMinutes = bakeMin,
                coolingActualMinutes = coolingMin,
                ambientTempC = ambientTempC,
                ovenClosedDeltaMin = ovenClosedDelta,
                ovenOpenDeltaMin = ovenOpenDelta,
                ovenUpsideDownDeltaMin = ovenUpsideDelta,
                parentBakeUuid = parentBakeUuid,
                batchUuid = batchUuid,
                version = version,
                shareWithFamily = shareWithFamily,
                lastUpdatedByName = lastUpdatedByName,
                tempSamples = tempSamples,
                forecastPoints = forecastPoints
            )
        }
        return result
    }

    private fun escape(value: String): String = value
        .replace("%", "%25")
        .replace("\t", "%09")
        .replace("\n", "%0A")
        .replace("\r", "%0D")
        .replace(",", "%2C")
        .replace(":", "%3A")

    private fun unescape(value: String): String = value
        .replace("%3A", ":")
        .replace("%2C", ",")
        .replace("%0D", "\r")
        .replace("%0A", "\n")
        .replace("%09", "\t")
        .replace("%25", "%")
}
