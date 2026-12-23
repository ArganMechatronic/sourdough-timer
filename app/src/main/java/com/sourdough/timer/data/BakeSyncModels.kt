package com.sourdough.timer.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

const val DEFAULT_SERVER_BASE_URL = "http://10.0.2.2:8765"

enum class BakeSyncStatus(val code: String) {
    IDLE("idle"),
    SYNCING("syncing"),
    SYNCED("synced"),
    FAILED("failed");

    companion object {
        fun fromCode(code: String?): BakeSyncStatus = when (code) {
            "syncing" -> SYNCING
            "synced" -> SYNCED
            "failed" -> FAILED
            else -> IDLE
        }
    }
}

data class BakeIngredientPayload(
    val sku: String,
    val category: String,
    val name: String,
    val grams: Double,
    val bakersPct: Double,
    val flourSharePct: Double? = null,
    val brandOrOrigin: String = "",
    val lotOrSkuNote: String = ""
)

data class BakeSyncPayload(
    val bakeUuid: String,
    val breadCooked: String,
    val date: String,
    val weightGrams: Int,
    val prepTimeMinutes: Int,
    val loafCount: Int,
    val flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
    val slot: Int = 0,
    val bakeStage: String = BakeStage.PREPARATION.code,
    val ovenPhase: String = OvenPhase.CLOSED.code,
    val timerStatus: String = TimerStatus.IDLE.code,
    val accumulatedPrepMs: Long = 0L,
    val fridgeStartMs: Long? = null,
    val stageStartMs: Long? = null,
    val pausedElapsedMs: Long = 0L,
    val checkedSteps: List<Int> = emptyList(),
    val checkedIngredients: List<String> = emptyList(),
    val notes: String = "",
    val presetId: String = FlourMixPreset.CLASSIC_COUNTRY.id,
    val hydrationPct: Double = 72.0,
    val waterGrams: Int = 360,
    val saltGrams: Int = 11,
    val starterGrams: Int = 100,
    val totalSeedGrams: Int = 0,
    val foldCount: Int = BULK_FOLD_COUNT,
    val completedFoldCount: Int = 0,
    val autolyseMinutes: Int = 0,
    val bulkMinutes: Int = 300,
    val coldProofMinutes: Int = 0,
    val bakeMinutes: Int = 50,
    val coolingMinutes: Int = 60,
    val ambientTempC: Double? = null,
    val outcome: String = "unknown",
    val ingredients: List<BakeIngredientPayload> = emptyList()
)

data class PersistedBakeRecord(
    val id: Int,
    val bakeUuid: String,
    val breadCooked: String,
    val date: String,
    val weightGrams: Int,
    val prepTimeMinutes: Int,
    val loafCount: Int,
    val createdAt: String,
    val flourGrams: Int = ScalingCalculator.DEFAULT_FLOUR_GRAMS,
    val slot: Int = 0,
    val bakeStage: String = BakeStage.COMPLETED.code,
    val ovenPhase: String = OvenPhase.CLOSED.code,
    val timerStatus: String = TimerStatus.FINISHED.code,
    val accumulatedPrepMs: Long = 0L,
    val fridgeStartMs: Long? = null,
    val stageStartMs: Long? = null,
    val pausedElapsedMs: Long = 0L,
    val checkedSteps: List<Int> = emptyList(),
    val checkedIngredients: List<String> = emptyList(),
    val notes: String = "",
    val updatedAt: String = "",
    val presetId: String = FlourMixPreset.CLASSIC_COUNTRY.id,
    val hydrationPct: Double = 72.0,
    val waterGrams: Int = 360,
    val saltGrams: Int = 11,
    val starterGrams: Int = 100,
    val totalSeedGrams: Int = 0,
    val foldCount: Int = BULK_FOLD_COUNT,
    val completedFoldCount: Int = 0,
    val autolyseMinutes: Int = 0,
    val bulkMinutes: Int = 300,
    val coldProofMinutes: Int = 0,
    val bakeMinutes: Int = 50,
    val coolingMinutes: Int = 60,
    val ambientTempC: Double? = null,
    val outcome: String = "unknown",
    val ingredients: List<BakeIngredientPayload> = emptyList(),
    val photoCount: Int = 0,
    val primaryPhotoUrl: String? = null
)

data class UploadedPhotoRecord(
    val id: Int,
    val photoUuid: String,
    val bakeUuid: String,
    val mimeType: String,
    val fileSizeBytes: Int,
    val sha256Hex: String,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val caption: String = "",
    val isPrimary: Boolean = true,
    val url: String = "",
    val createdAt: String = ""
)

data class FlourMixTotals(
    val whiteWheatGrams: Double = 0.0,
    val wholemealGrams: Double = 0.0,
    val ryeGrams: Double = 0.0,
    val speltGrams: Double = 0.0,
    val seedGrams: Double = 0.0
)

data class PresetStat(
    val presetId: String,
    val bakeCount: Int,
    val totalFlourGrams: Int
)

data class SeedStat(
    val sku: String,
    val nameEn: String,
    val nameFr: String,
    val totalGrams: Double,
    val bakeCount: Int
)

data class RecentBakeStat(
    val bakeUuid: String,
    val breadCooked: String,
    val cookedDate: String,
    val flourGrams: Int,
    val weightGrams: Int,
    val hydrationPct: Double,
    val loafCount: Int,
    val prepTimeMinutes: Int,
    val presetId: String,
    val bakeStage: String,
    val hasPhoto: Boolean,
    val primaryPhotoUrl: String? = null
)

data class BakeStatsResponse(
    val totalBakes: Int,
    val completedBakes: Int,
    val activeBakes: Int,
    val totalLoaves: Int,
    val totalFlourGrams: Int,
    val totalDoughWeightGrams: Int,
    val avgFlourGrams: Double,
    val avgHydrationPct: Double,
    val avgPrepTimeMinutes: Double,
    val totalPhotos: Int,
    val flourMixTotals: FlourMixTotals,
    val presetBreakdown: List<PresetStat>,
    val seedBreakdown: List<SeedStat>,
    val recentSeries: List<RecentBakeStat>
)

data class BatchSyncResponse(
    val bakes: List<PersistedBakeRecord>,
    val syncedCount: Int
)

data class ServerHealthStatus(
    val status: String,
    val schemaVersion: Int
)

sealed class BakeSyncResult<out T> {
    data class Success<T>(
        val data: T,
        val httpStatus: Int
    ) : BakeSyncResult<T>()

    data class Failure(
        val message: String,
        val httpStatus: Int? = null,
        val isOffline: Boolean = false
    ) : BakeSyncResult<Nothing>()
}

object BakeSyncFormatter {
    fun formatUtcIso8601(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        formatter.timeZone = TimeZone.getTimeZone("UTC")
        return formatter.format(Date(epochMs))
    }

    fun defaultBreadCookedName(flourGrams: Int, lang: AppLanguage): String = when (lang) {
        AppLanguage.FR -> "Pain au levain • ${flourGrams}g"
        AppLanguage.EN -> "Country Sourdough • ${flourGrams}g"
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return DEFAULT_SERVER_BASE_URL
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    fun buildBakeRecord(
        bake: BakeSession,
        lang: AppLanguage,
        nowMs: Long = System.currentTimeMillis()
    ): BakeSyncPayload {
        val ingredients = bake.currentIngredients()
        val timings = bake.currentTimings()
        val bakeUuid = bake.serverUuid.trim().ifEmpty { UUID.randomUUID().toString() }
        val breadName = bake.name.trim().ifEmpty {
            defaultBreadCookedName(bake.flourGrams, lang)
        }
        val prepMinutes = (bake.totalBakePrepMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)

        val liveFoldCount = if (bake.completedFoldCount > 0) {
            bake.completedFoldCount
        } else if (bake.bakeStage == BakeStage.BULK_FERMENTATION) {
            bake.checkedIds.count { it in 1..BULK_FOLD_COUNT }
        } else {
            0
        }

        val autolyseMin = if (bake.autolyseActualMinutes > 0) {
            bake.autolyseActualMinutes
        } else if (bake.bakeStage == BakeStage.PREPARATION) {
            (bake.currentStageElapsedMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val bulkMin = if (bake.bulkActualMinutes > 0) {
            bake.bulkActualMinutes
        } else if (bake.bakeStage == BakeStage.BULK_FERMENTATION) {
            (bake.currentStageElapsedMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val coldProofMin = if (bake.coldProofActualMinutes > 0) {
            bake.coldProofActualMinutes
        } else if (bake.bakeStage == BakeStage.COLD_PROOF) {
            (bake.fridgeElapsedMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val bakeMin = if (bake.bakeActualMinutes > 0) {
            bake.bakeActualMinutes
        } else if (bake.bakeStage == BakeStage.BAKING) {
            (bake.currentStageElapsedMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val coolingMin = if (bake.coolingActualMinutes > 0) {
            bake.coolingActualMinutes
        } else if (bake.bakeStage == BakeStage.COMPLETED) {
            (bake.currentStageElapsedMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
        } else {
            0
        }

        val ingredientPayloads = ScalingCalculator.buildIngredientPayloads(
            flourGrams = bake.flourGrams,
            loafCount = bake.loafCount,
            flourMix = bake.flourMix
        )

        return BakeSyncPayload(
            bakeUuid = bakeUuid,
            breadCooked = breadName,
            date = formatUtcIso8601(nowMs),
            weightGrams = ingredients.totalDoughWeightGrams.coerceAtLeast(1),
            prepTimeMinutes = prepMinutes,
            loafCount = bake.loafCount.coerceAtLeast(1),
            flourGrams = ScalingCalculator.clampFlourGrams(bake.flourGrams),
            slot = bake.slot.coerceAtLeast(0),
            bakeStage = bake.bakeStage.code,
            ovenPhase = bake.ovenPhase.code,
            timerStatus = bake.status.code,
            accumulatedPrepMs = bake.accumulatedPrepMs.coerceAtLeast(0L),
            fridgeStartMs = bake.fridgeStartTimestamp,
            stageStartMs = bake.startTimestamp,
            pausedElapsedMs = bake.pausedElapsedMs.coerceAtLeast(0L),
            checkedSteps = bake.checkedIds.sorted(),
            checkedIngredients = bake.checkedIngredients.sorted(),
            notes = "",
            presetId = ingredients.flourMix.presetId,
            hydrationPct = ingredients.hydrationPct,
            waterGrams = ingredients.waterNominalGrams,
            saltGrams = ingredients.saltGrams,
            starterGrams = ingredients.activeStarterGrams,
            totalSeedGrams = ingredients.totalSeedGrams,
            foldCount = BULK_FOLD_COUNT,
            completedFoldCount = liveFoldCount,
            autolyseMinutes = autolyseMin,
            bulkMinutes = bulkMin,
            coldProofMinutes = coldProofMin,
            bakeMinutes = bakeMin,
            coolingMinutes = coolingMin,
            ambientTempC = ScalingCalculator.clampAmbientTempC(bake.ambientTempC),
            outcome = "unknown",
            ingredients = ingredientPayloads
        )
    }
}

/**
 * Pure-Kotlin JSON serializer/parser avoiding android.jar org.json.* stubs in JVM unit tests.
 */
object BakeJsonCodec {

    fun encodeBakeRecord(payload: BakeSyncPayload): String = serializeBakePayload(payload)

    fun serializeBakePayload(payload: BakeSyncPayload): String {
        return buildString {
            append('{')
            append("\"bake_uuid\":").append(quoteString(payload.bakeUuid)).append(',')
            append("\"bread_cooked\":").append(quoteString(payload.breadCooked)).append(',')
            append("\"date\":").append(quoteString(payload.date)).append(',')
            append("\"weight_grams\":").append(payload.weightGrams).append(',')
            append("\"prep_time_minutes\":").append(payload.prepTimeMinutes).append(',')
            append("\"loaf_count\":").append(payload.loafCount).append(',')
            append("\"flour_grams\":").append(payload.flourGrams).append(',')
            append("\"slot\":").append(payload.slot).append(',')
            append("\"bake_stage\":").append(quoteString(payload.bakeStage)).append(',')
            append("\"oven_phase\":").append(quoteString(payload.ovenPhase)).append(',')
            append("\"timer_status\":").append(quoteString(payload.timerStatus)).append(',')
            append("\"accumulated_prep_ms\":").append(payload.accumulatedPrepMs).append(',')
            append("\"fridge_start_ms\":").append(payload.fridgeStartMs?.toString() ?: "null").append(',')
            append("\"stage_start_ms\":").append(payload.stageStartMs?.toString() ?: "null").append(',')
            append("\"paused_elapsed_ms\":").append(payload.pausedElapsedMs).append(',')
            append("\"checked_steps\":").append(serializeIntList(payload.checkedSteps)).append(',')
            append("\"checked_ingredients\":").append(serializeStringList(payload.checkedIngredients)).append(',')
            append("\"notes\":").append(quoteString(payload.notes)).append(',')
            append("\"preset_id\":").append(quoteString(payload.presetId)).append(',')
            append("\"hydration_pct\":").append(formatDouble(payload.hydrationPct)).append(',')
            append("\"water_grams\":").append(payload.waterGrams).append(',')
            append("\"salt_grams\":").append(payload.saltGrams).append(',')
            append("\"starter_grams\":").append(payload.starterGrams).append(',')
            append("\"total_seed_grams\":").append(payload.totalSeedGrams).append(',')
            append("\"fold_count\":").append(payload.foldCount).append(',')
            append("\"completed_fold_count\":").append(payload.completedFoldCount).append(',')
            append("\"autolyse_minutes\":").append(payload.autolyseMinutes).append(',')
            append("\"bulk_minutes\":").append(payload.bulkMinutes).append(',')
            append("\"cold_proof_minutes\":").append(payload.coldProofMinutes).append(',')
            append("\"bake_minutes\":").append(payload.bakeMinutes).append(',')
            append("\"cooling_minutes\":").append(payload.coolingMinutes).append(',')
            append("\"ambient_temp_c\":").append(payload.ambientTempC?.let { formatDouble(it) } ?: "null").append(',')
            append("\"outcome\":").append(quoteString(payload.outcome))
            if (payload.ingredients.isNotEmpty()) {
                append(",\"ingredients\":").append(serializeIngredients(payload.ingredients))
            }
            append('}')
        }
    }

    private fun serializeIngredients(items: List<BakeIngredientPayload>): String {
        return buildString {
            append('[')
            items.forEachIndexed { index, item ->
                if (index > 0) append(',')
                append('{')
                append("\"sku\":").append(quoteString(item.sku)).append(',')
                append("\"category\":").append(quoteString(item.category)).append(',')
                append("\"name\":").append(quoteString(item.name)).append(',')
                append("\"grams\":").append(formatDouble(item.grams)).append(',')
                append("\"bakers_pct\":").append(formatDouble(item.bakersPct)).append(',')
                append("\"flour_share_pct\":").append(item.flourSharePct?.let { formatDouble(it) } ?: "null").append(',')
                append("\"brand_or_origin\":").append(quoteString(item.brandOrOrigin)).append(',')
                append("\"lot_or_sku_note\":").append(quoteString(item.lotOrSkuNote))
                append('}')
            }
            append(']')
        }
    }

    private fun formatDouble(value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return safe.toString()
    }

    fun serializeBatchSync(payloads: List<BakeSyncPayload>): String {
        return buildString {
            append("{\"bakes\":[")
            payloads.forEachIndexed { index, payload ->
                if (index > 0) append(',')
                append(serializeBakePayload(payload))
            }
            append("]}")
        }
    }

    fun parsePersistedBake(json: String): PersistedBakeRecord {
        val obj = parseObject(json)
        return mapToPersistedBake(obj)
    }

    fun parseBakeList(json: String): List<PersistedBakeRecord> {
        val obj = parseObject(json)
        val rawBakes = obj["bakes"] as? List<*>
            ?: throw IllegalArgumentException("Missing 'bakes' array in JSON response.")
        return rawBakes.map { item ->
            @Suppress("UNCHECKED_CAST")
            val itemMap = item as? Map<String, Any?>
                ?: throw IllegalArgumentException("Invalid bake entry in 'bakes' array.")
            mapToPersistedBake(itemMap)
        }
    }

    fun parseBatchSyncResponse(json: String): BatchSyncResponse {
        val obj = parseObject(json)
        val rawBakes = obj["bakes"] as? List<*>
            ?: throw IllegalArgumentException("Missing 'bakes' array in batch sync response.")
        val bakes = rawBakes.map { item ->
            @Suppress("UNCHECKED_CAST")
            val itemMap = item as? Map<String, Any?>
                ?: throw IllegalArgumentException("Invalid bake entry in 'bakes' array.")
            mapToPersistedBake(itemMap)
        }
        val syncedCount = optionalInt(obj, "synced_count") ?: bakes.size
        return BatchSyncResponse(bakes = bakes, syncedCount = syncedCount)
    }

    fun parseHealth(json: String): ServerHealthStatus {
        val obj = parseObject(json)
        val status = requireString(obj, "status")
        val schemaVersion = requireInt(obj, "schema_version")
        return ServerHealthStatus(status = status, schemaVersion = schemaVersion)
    }

    fun parseUploadedPhoto(json: String): UploadedPhotoRecord {
        val obj = parseObject(json)
        return UploadedPhotoRecord(
            id = requireInt(obj, "id"),
            photoUuid = requireString(obj, "photo_uuid"),
            bakeUuid = requireString(obj, "bake_uuid"),
            mimeType = requireString(obj, "mime_type"),
            fileSizeBytes = requireInt(obj, "file_size_bytes"),
            sha256Hex = requireString(obj, "sha256_hex"),
            widthPx = optionalInt(obj, "width_px"),
            heightPx = optionalInt(obj, "height_px"),
            caption = optionalString(obj, "caption") ?: "",
            isPrimary = optionalBoolean(obj, "is_primary") ?: true,
            url = optionalString(obj, "url") ?: "",
            createdAt = optionalString(obj, "created_at") ?: ""
        )
    }

    fun parseStatsResponse(json: String): BakeStatsResponse {
        val obj = parseObject(json)
        val mixMap = optionalObject(obj, "flour_mix_totals")
        val flourMixTotals = FlourMixTotals(
            whiteWheatGrams = mixMap?.let { optionalDouble(it, "white_wheat_grams") } ?: 0.0,
            wholemealGrams = mixMap?.let { optionalDouble(it, "wholemeal_grams") } ?: 0.0,
            ryeGrams = mixMap?.let { optionalDouble(it, "rye_grams") } ?: 0.0,
            speltGrams = mixMap?.let { optionalDouble(it, "spelt_grams") } ?: 0.0,
            seedGrams = mixMap?.let { optionalDouble(it, "seed_grams") } ?: 0.0
        )

        val presetBreakdown = optionalObjectList(obj, "preset_breakdown").map { p ->
            PresetStat(
                presetId = optionalString(p, "preset_id") ?: FlourMixPreset.CLASSIC_COUNTRY.id,
                bakeCount = optionalInt(p, "bake_count") ?: 0,
                totalFlourGrams = optionalInt(p, "total_flour_grams") ?: 0
            )
        }

        val seedBreakdown = optionalObjectList(obj, "seed_breakdown").map { s ->
            SeedStat(
                sku = requireString(s, "sku"),
                nameEn = optionalString(s, "name_en") ?: "",
                nameFr = optionalString(s, "name_fr") ?: "",
                totalGrams = optionalDouble(s, "total_grams") ?: 0.0,
                bakeCount = optionalInt(s, "bake_count") ?: 0
            )
        }

        val recentSeries = optionalObjectList(obj, "recent_series").map { r ->
            RecentBakeStat(
                bakeUuid = requireString(r, "bake_uuid"),
                breadCooked = requireString(r, "bread_cooked"),
                cookedDate = requireString(r, "cooked_date"),
                flourGrams = optionalInt(r, "flour_grams") ?: 0,
                weightGrams = optionalInt(r, "weight_grams") ?: 0,
                hydrationPct = optionalDouble(r, "hydration_pct") ?: 72.0,
                loafCount = optionalInt(r, "loaf_count") ?: 1,
                prepTimeMinutes = optionalInt(r, "prep_time_minutes") ?: 0,
                presetId = optionalString(r, "preset_id") ?: FlourMixPreset.CLASSIC_COUNTRY.id,
                bakeStage = optionalString(r, "bake_stage") ?: BakeStage.COMPLETED.code,
                hasPhoto = optionalBoolean(r, "has_photo") ?: false,
                primaryPhotoUrl = optionalString(r, "primary_photo_url")
            )
        }

        return BakeStatsResponse(
            totalBakes = optionalInt(obj, "total_bakes") ?: 0,
            completedBakes = optionalInt(obj, "completed_bakes") ?: 0,
            activeBakes = optionalInt(obj, "active_bakes") ?: 0,
            totalLoaves = optionalInt(obj, "total_loaves") ?: 0,
            totalFlourGrams = optionalInt(obj, "total_flour_grams") ?: 0,
            totalDoughWeightGrams = optionalInt(obj, "total_dough_weight_grams") ?: 0,
            avgFlourGrams = optionalDouble(obj, "avg_flour_grams") ?: 0.0,
            avgHydrationPct = optionalDouble(obj, "avg_hydration_pct") ?: 0.0,
            avgPrepTimeMinutes = optionalDouble(obj, "avg_prep_time_minutes") ?: 0.0,
            totalPhotos = optionalInt(obj, "total_photos") ?: 0,
            flourMixTotals = flourMixTotals,
            presetBreakdown = presetBreakdown,
            seedBreakdown = seedBreakdown,
            recentSeries = recentSeries
        )
    }

    fun parseErrorMessage(json: String): String? {
        return try {
            val obj = parseObject(json)
            obj["error"] as? String
        } catch (_: Exception) {
            null
        }
    }

    fun quoteString(value: String): String {
        val sb = StringBuilder(value.length + 2)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(Locale.US, ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun serializeIntList(items: List<Int>): String =
        items.joinToString(prefix = "[", postfix = "]", separator = ",")

    private fun serializeStringList(items: List<String>): String =
        items.joinToString(prefix = "[", postfix = "]", separator = ",") { quoteString(it) }

    private fun mapToPersistedBake(obj: Map<String, Any?>): PersistedBakeRecord {
        return PersistedBakeRecord(
            id = requireInt(obj, "id"),
            bakeUuid = requireString(obj, "bake_uuid"),
            breadCooked = requireString(obj, "bread_cooked"),
            date = requireString(obj, "date"),
            weightGrams = requireInt(obj, "weight_grams"),
            prepTimeMinutes = requireInt(obj, "prep_time_minutes"),
            loafCount = requireInt(obj, "loaf_count"),
            createdAt = requireString(obj, "created_at"),
            flourGrams = optionalInt(obj, "flour_grams") ?: ScalingCalculator.DEFAULT_FLOUR_GRAMS,
            slot = optionalInt(obj, "slot") ?: 0,
            bakeStage = optionalString(obj, "bake_stage") ?: BakeStage.COMPLETED.code,
            ovenPhase = optionalString(obj, "oven_phase") ?: OvenPhase.CLOSED.code,
            timerStatus = optionalString(obj, "timer_status") ?: TimerStatus.FINISHED.code,
            accumulatedPrepMs = optionalLong(obj, "accumulated_prep_ms") ?: 0L,
            fridgeStartMs = optionalLong(obj, "fridge_start_ms"),
            stageStartMs = optionalLong(obj, "stage_start_ms"),
            pausedElapsedMs = optionalLong(obj, "paused_elapsed_ms") ?: 0L,
            checkedSteps = optionalIntList(obj, "checked_steps"),
            checkedIngredients = optionalStringList(obj, "checked_ingredients"),
            notes = optionalString(obj, "notes") ?: "",
            updatedAt = optionalString(obj, "updated_at") ?: "",
            presetId = optionalString(obj, "preset_id") ?: FlourMixPreset.CLASSIC_COUNTRY.id,
            hydrationPct = optionalDouble(obj, "hydration_pct") ?: 72.0,
            waterGrams = optionalInt(obj, "water_grams") ?: 360,
            saltGrams = optionalInt(obj, "salt_grams") ?: 11,
            starterGrams = optionalInt(obj, "starter_grams") ?: 100,
            totalSeedGrams = optionalInt(obj, "total_seed_grams") ?: 0,
            foldCount = optionalInt(obj, "fold_count") ?: BULK_FOLD_COUNT,
            completedFoldCount = optionalInt(obj, "completed_fold_count") ?: 0,
            autolyseMinutes = optionalInt(obj, "autolyse_minutes") ?: 0,
            bulkMinutes = optionalInt(obj, "bulk_minutes") ?: 300,
            coldProofMinutes = optionalInt(obj, "cold_proof_minutes") ?: 0,
            bakeMinutes = optionalInt(obj, "bake_minutes") ?: 50,
            coolingMinutes = optionalInt(obj, "cooling_minutes") ?: 60,
            ambientTempC = optionalDouble(obj, "ambient_temp_c"),
            outcome = optionalString(obj, "outcome") ?: "unknown",
            ingredients = optionalIngredientList(obj, "ingredients"),
            photoCount = optionalInt(obj, "photo_count") ?: 0,
            primaryPhotoUrl = optionalString(obj, "primary_photo_url")
        )
    }

    private fun optionalIngredientList(obj: Map<String, Any?>, key: String): List<BakeIngredientPayload> {
        return optionalObjectList(obj, key).map { item ->
            BakeIngredientPayload(
                sku = requireString(item, "sku"),
                category = optionalString(item, "category") ?: "other",
                name = optionalString(item, "name") ?: "",
                grams = optionalDouble(item, "grams") ?: 0.0,
                bakersPct = optionalDouble(item, "bakers_pct") ?: 0.0,
                flourSharePct = optionalDouble(item, "flour_share_pct"),
                brandOrOrigin = optionalString(item, "brand_or_origin") ?: "",
                lotOrSkuNote = optionalString(item, "lot_or_sku_note") ?: ""
            )
        }
    }

    private fun optionalObject(obj: Map<String, Any?>, key: String): Map<String, Any?>? {
        @Suppress("UNCHECKED_CAST")
        return obj[key] as? Map<String, Any?>
    }

    private fun optionalObjectList(obj: Map<String, Any?>, key: String): List<Map<String, Any?>> {
        val raw = obj[key] as? List<*> ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        return raw.mapNotNull { it as? Map<String, Any?> }
    }

    private fun optionalDouble(obj: Map<String, Any?>, key: String): Double? =
        (obj[key] as? Number)?.toDouble()

    private fun optionalBoolean(obj: Map<String, Any?>, key: String): Boolean? {
        val value = obj[key] ?: return null
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            else -> null
        }
    }

    private fun requireString(obj: Map<String, Any?>, key: String): String {
        val value = obj[key] as? String
            ?: throw IllegalArgumentException("Missing or non-string field '$key'.")
        return value
    }

    private fun optionalString(obj: Map<String, Any?>, key: String): String? =
        obj[key] as? String

    private fun requireInt(obj: Map<String, Any?>, key: String): Int {
        val number = obj[key] as? Number
            ?: throw IllegalArgumentException("Missing or non-numeric field '$key'.")
        return number.toInt()
    }

    private fun optionalInt(obj: Map<String, Any?>, key: String): Int? =
        (obj[key] as? Number)?.toInt()

    private fun optionalLong(obj: Map<String, Any?>, key: String): Long? =
        (obj[key] as? Number)?.toLong()

    private fun optionalIntList(obj: Map<String, Any?>, key: String): List<Int> {
        val raw = obj[key] as? List<*> ?: return emptyList()
        return raw.mapNotNull { (it as? Number)?.toInt() }
    }

    private fun optionalStringList(obj: Map<String, Any?>, key: String): List<String> {
        val raw = obj[key] as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }
    }

    private fun parseObject(json: String): Map<String, Any?> {
        val parser = JsonParser(json)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing JSON characters.")
        }
        @Suppress("UNCHECKED_CAST")
        return value as? Map<String, Any?>
            ?: throw IllegalArgumentException("Expected JSON object.")
    }

    private class JsonParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (pos >= input.length) {
                throw IllegalArgumentException("Unexpected end of JSON input.")
            }
            return when (val ch = input[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at index $pos.")
            }
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            skipWhitespace()
            val result = LinkedHashMap<String, Any?>()
            if (peek() == '}') {
                pos++
                return result
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') {
                    throw IllegalArgumentException("Expected object key string at index $pos.")
                }
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                result[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos.")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            skipWhitespace()
            val result = ArrayList<Any?>()
            if (peek() == ']') {
                pos++
                return result
            }
            while (true) {
                result.add(parseValue())
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return result
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos.")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < input.length) {
                val ch = input[pos++]
                when (ch) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) {
                            throw IllegalArgumentException("Unterminated JSON escape.")
                        }
                        when (val esc = input[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > input.length) {
                                    throw IllegalArgumentException("Incomplete unicode escape.")
                                }
                                val hex = input.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid JSON escape '\\$esc'.")
                        }
                    }
                    else -> sb.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string.")
        }

        private fun parseBoolean(): Boolean {
            return if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean literal at index $pos.")
            }
        }

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null literal at index $pos.")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < input.length && input[pos] == '.') {
                isFloat = true
                pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                while (pos < input.length && input[pos] in '0'..'9') pos++
            }
            val raw = input.substring(start, pos)
            return if (isFloat) raw.toDouble() else raw.toLong()
        }

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        private fun expect(expected: Char) {
            if (pos >= input.length || input[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at index $pos.")
            }
            pos++
        }
    }
}
