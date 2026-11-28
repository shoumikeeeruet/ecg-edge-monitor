package com.rongon.ecgmonitor.data.export

import com.rongon.ecgmonitor.domain.model.EcgReading
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Builds CSV text from readings. Pure Kotlin so it is unit-testable. */
object CsvExporter {

    val HEADER = listOf(
        "session_id", "timestamp", "timestamp_ms", "quality", "quality_conf", "rhythm", "rhythm_conf",
        "N", "S", "V", "lead_off", "hr", "seq", "device_uptime_ms",
    )

    /** [rows] = pairs of (sessionId, reading). Timestamps are ISO-8601 in [timeZone]. */
    fun build(rows: List<Pair<Long, EcgReading>>, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).apply { this.timeZone = timeZone }
        val sb = StringBuilder()
        sb.append(HEADER.joinToString(",")).append('\n')
        for ((sessionId, r) in rows) {
            sb.append(
                listOf(
                    sessionId.toString(),
                    fmt.format(Date(r.phoneTimestamp)),
                    r.phoneTimestamp.toString(),
                    r.quality.name,
                    r.qualityConf?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                    r.rhythm.name,
                    r.rhythmConf?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
                    r.nCount?.toString().orEmpty(),
                    r.sCount?.toString().orEmpty(),
                    r.vCount?.toString().orEmpty(),
                    r.leadOff.toString(),
                    r.hr?.toString().orEmpty(),
                    r.seq?.toString().orEmpty(),
                    r.deviceUptimeMs?.toString().orEmpty(),
                ).joinToString(","),
            ).append('\n')
        }
        return sb.toString()
    }
}
