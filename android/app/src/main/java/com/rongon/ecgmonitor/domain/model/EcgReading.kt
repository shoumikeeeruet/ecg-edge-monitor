package com.rongon.ecgmonitor.domain.model

/** Signal quality reported by the on-device quality model. */
enum class QualityLabel {
    GOOD, USABLE, BAD, UNKNOWN;

    companion object {
        /** Case-insensitive mapping; unknown text becomes [UNKNOWN] instead of failing. */
        fun from(raw: String?): QualityLabel = when (raw?.trim()?.lowercase()) {
            "good" -> GOOD
            "usable" -> USABLE
            "bad" -> BAD
            else -> UNKNOWN
        }
    }
}

/** Rhythm class reported for a 10 s window. */
enum class RhythmLabel {
    NORMAL, AF, OTHER, UNKNOWN;

    companion object {
        /** Case-insensitive mapping; unknown text becomes [UNKNOWN] instead of failing. */
        fun from(raw: String?): RhythmLabel = when (raw?.trim()?.lowercase()) {
            "normal", "n", "nsr" -> NORMAL
            "af", "afib", "a" -> AF
            "other", "o" -> OTHER
            else -> UNKNOWN
        }
    }
}

/**
 * One result frame sent by the device (normally every 5 s).
 *
 * [phoneTimestamp] is always set by the app when the frame arrives; device fields are optional.
 */
data class EcgReading(
    val phoneTimestamp: Long,
    val version: Int = 1,
    val seq: Long? = null,
    val deviceUptimeMs: Long? = null,
    val leadOff: Boolean,
    val quality: QualityLabel,
    val qualityConf: Float? = null,
    val rhythm: RhythmLabel,
    val rhythmConf: Float? = null,
    val nCount: Int? = null,
    val sCount: Int? = null,
    val vCount: Int? = null,
    val hr: Int? = null,
) {
    /** A reading is trustworthy only when the electrode is on and quality is not Bad. */
    val isValid: Boolean
        get() = !leadOff && quality != QualityLabel.BAD && quality != QualityLabel.UNKNOWN
}
