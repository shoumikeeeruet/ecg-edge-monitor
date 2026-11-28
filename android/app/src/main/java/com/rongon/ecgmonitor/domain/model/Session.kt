package com.rongon.ecgmonitor.domain.model

/** One monitoring period (from connect to disconnect). */
data class Session(
    val id: Long,
    val startTime: Long,
    val endTime: Long?,
    val deviceName: String,
    val transportType: TransportType,
)

/** A stored alert. */
data class StoredAlert(
    val id: Long,
    val sessionId: Long,
    val timestamp: Long,
    val type: AlertType,
    val message: String,
)

/** Summary numbers for a session, computed by [com.rongon.ecgmonitor.domain.stats.SessionStatsCalculator]. */
data class SessionStats(
    val readingCount: Int = 0,
    val durationMs: Long = 0,
    val normalPercent: Float = 0f,
    val afPercent: Float = 0f,
    val otherPercent: Float = 0f,
    val afEpisodes: Int = 0,
    val longestAfMs: Long = 0,
    val totalN: Int = 0,
    val totalS: Int = 0,
    val totalV: Int = 0,
    val badQualityPercent: Float = 0f,
    val leadOffPercent: Float = 0f,
)
