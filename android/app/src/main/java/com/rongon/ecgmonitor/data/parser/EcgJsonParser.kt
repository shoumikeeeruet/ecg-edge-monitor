package com.rongon.ecgmonitor.data.parser

import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Tolerant parser for one NDJSON line sent by the ESP32 (schema v1, see docs/ESP32_CONTRACT.md).
 *
 * - Unknown fields are ignored, optional fields may be missing.
 * - Labels are case-insensitive; unknown labels become `UNKNOWN`.
 * - Never throws: malformed input returns [Result.failure].
 */
object EcgJsonParser {

    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** Parses [line]. [now] is the phone timestamp stored with the reading. */
    fun parse(line: String, now: Long = System.currentTimeMillis()): Result<EcgReading> = runCatching {
        val trimmed = line.trim()
        require(trimmed.isNotEmpty()) { "Empty line" }
        val root = json.parseToJsonElement(trimmed) as? JsonObject
            ?: throw IllegalArgumentException("Not a JSON object")

        val leadOff = root.bool("lead_off")
            ?: throw IllegalArgumentException("Missing lead_off")
        val quality = root.obj("quality")
        val rhythm = root.obj("rhythm")
        val qualityLabel = quality?.string("label") ?: root.string("quality")
        val rhythmLabel = rhythm?.string("label") ?: root.string("rhythm")
        require(qualityLabel != null) { "Missing quality.label" }
        require(rhythmLabel != null) { "Missing rhythm.label" }
        val beats = root.obj("beats")

        EcgReading(
            phoneTimestamp = now,
            version = root.int("v") ?: 1,
            seq = root.long("seq"),
            deviceUptimeMs = root.long("t"),
            leadOff = leadOff,
            quality = QualityLabel.from(qualityLabel),
            qualityConf = quality?.float("conf")?.coerceIn(0f, 1f),
            rhythm = RhythmLabel.from(rhythmLabel),
            rhythmConf = rhythm?.float("conf")?.coerceIn(0f, 1f),
            nCount = beats?.int("N")?.coerceAtLeast(0),
            sCount = beats?.int("S")?.coerceAtLeast(0),
            vCount = beats?.int("V")?.coerceAtLeast(0),
            hr = root.int("hr")?.takeIf { it in 1..300 },
        )
    }

    private fun JsonObject.prim(key: String): JsonPrimitive? = this[key] as? JsonPrimitive
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
    private fun JsonObject.string(key: String): String? = prim(key)?.takeIf { it.isString }?.content
    private fun JsonObject.long(key: String): Long? = prim(key)?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
    private fun JsonObject.int(key: String): Int? = prim(key)?.let { it.intOrNull ?: it.doubleOrNull?.toInt() }
    private fun JsonObject.float(key: String): Float? = prim(key)?.doubleOrNull?.toFloat()
    private fun JsonObject.bool(key: String): Boolean? {
        val p: JsonElement = this[key] ?: return null
        if (p !is JsonPrimitive) return null
        return p.booleanOrNull ?: p.intOrNull?.let { it != 0 }
    }
}
