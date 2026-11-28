package com.rongon.ecgmonitor.domain.stats

import com.rongon.ecgmonitor.data.export.CsvExporter
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class SessionStatsCalculatorTest {

    private fun r(i: Int, rhythm: RhythmLabel, quality: QualityLabel = QualityLabel.GOOD, leadOff: Boolean = false, v: Int = 0) =
        EcgReading(
            phoneTimestamp = i * 5_000L,
            leadOff = leadOff,
            quality = quality,
            rhythm = rhythm,
            nCount = 6,
            sCount = 0,
            vCount = v,
            hr = 72,
        )

    @Test
    fun computesEpisodesAndPercentages() {
        val readings = listOf(
            r(0, RhythmLabel.NORMAL),
            r(1, RhythmLabel.AF),
            r(2, RhythmLabel.AF),
            r(3, RhythmLabel.AF, quality = QualityLabel.BAD), // breaks the episode, not counted
            r(4, RhythmLabel.AF),
            r(5, RhythmLabel.OTHER, leadOff = true, v = 1),
        )
        val s = SessionStatsCalculator.compute(readings)
        assertEquals(6, s.readingCount)
        assertEquals(2, s.afEpisodes)
        assertEquals(10_000L, s.longestAfMs)
        assertEquals(75f, s.afPercent, 0.01f) // 3 of 4 valid readings
        assertEquals(25f, s.normalPercent, 0.01f)
        assertEquals(1, s.totalV)
        assertEquals(36, s.totalN)
        assertTrue(s.badQualityPercent > 16f)
        assertTrue(s.leadOffPercent > 16f)
        assertEquals(30_000L, s.durationMs)
    }

    @Test
    fun emptySession_isZero() {
        val s = SessionStatsCalculator.compute(emptyList(), 0L, 60_000L)
        assertEquals(0, s.readingCount)
        assertEquals(60_000L, s.durationMs)
    }

    @Test
    fun csvHasHeaderAndRows() {
        val csv = CsvExporter.build(listOf(7L to r(1, RhythmLabel.AF)), TimeZone.getTimeZone("UTC"))
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("session_id,timestamp,timestamp_ms,quality"))
        assertTrue(lines[1].startsWith("7,1970-01-01T00:00:05Z,5000,GOOD"))
        assertEquals(CsvExporter.HEADER.size, lines[1].split(",").size)
    }
}
