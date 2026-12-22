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
    val notes: String = ""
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
    val updatedAt: String = ""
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
        val bakeUuid = bake.serverUuid.trim().ifEmpty { UUID.randomUUID().toString() }
        val breadName = bake.name.trim().ifEmpty {
            defaultBreadCookedName(bake.flourGrams, lang)
        }
        val prepMinutes = (bake.totalBakePrepMs(nowMs) / 60_000L).toInt().coerceAtLeast(0)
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
            notes = ""
        )
    }
}

/**
 * Pure-Kotlin JSON serializer/parser avoiding android.jar org.json.* stubs in JVM unit tests.
 */
object BakeJsonCodec {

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
            append("\"notes\":").append(quoteString(payload.notes))
            append('}')
        }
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
            updatedAt = optionalString(obj, "updated_at") ?: ""
        )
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
