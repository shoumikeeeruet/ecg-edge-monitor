package com.rongon.ecgmonitor.domain.stats

import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.domain.model.SessionStats

/** Computes [SessionStats] from the readings of one session. Pure Kotlin. */
object SessionStatsCalculator {

    /** Nominal time covered by one reading (the device reports every 5 s). */
    const val REPORT_INTERVAL_MS = 5_000L

    fun compute(readings: List<EcgReading>, startTime: Long? = null, endTime: Long? = null): SessionStats {
        if (readings.isEmpty()) {
            val d = if (startTime != null && endTime != null) (endTime - startTime).coerceAtLeast(0) else 0
            return SessionStats(durationMs = d)
        }
        val sorted = readings.sortedBy { it.phoneTimestamp }
        val start = startTime ?: sorted.first().phoneTimestamp
        val end = endTime ?: (sorted.last().phoneTimestamp + REPORT_INTERVAL_MS)

        val valid = sorted.filter { it.isValid }
        fun pct(count: Int, total: Int) = if (total == 0) 0f else count * 100f / total

        var episodes = 0
        var run = 0
        var longestRun = 0
        for (r in sorted) {
            if (r.isValid && r.rhythm == RhythmLabel.AF) {
                if (run == 0) episodes++
                run++
                if (run > longestRun) longestRun = run
            } else {
                run = 0
            }
        }

        return SessionStats(
            readingCount = sorted.size,
            durationMs = (end - start).coerceAtLeast(0),
            normalPercent = pct(valid.count { it.rhythm == RhythmLabel.NORMAL }, valid.size),
            afPercent = pct(valid.count { it.rhythm == RhythmLabel.AF }, valid.size),
            otherPercent = pct(valid.count { it.rhythm == RhythmLabel.OTHER }, valid.size),
            afEpisodes = episodes,
            longestAfMs = longestRun * REPORT_INTERVAL_MS,
            totalN = sorted.sumOf { it.nCount ?: 0 },
            totalS = sorted.sumOf { it.sCount ?: 0 },
            totalV = sorted.sumOf { it.vCount ?: 0 },
            badQualityPercent = pct(sorted.count { !it.leadOff && it.quality == QualityLabel.BAD }, sorted.size),
            leadOffPercent = pct(sorted.count { it.leadOff }, sorted.size),
        )
    }
}
