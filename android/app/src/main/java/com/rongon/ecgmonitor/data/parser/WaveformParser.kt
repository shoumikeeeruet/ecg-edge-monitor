package com.rongon.ecgmonitor.data.parser

import com.rongon.ecgmonitor.domain.model.WaveformBatch

/** Parses live waveform lines: `W,<seq>,<s1>,<s2>,...` (decimal ints, no spaces needed). */
object WaveformParser {

    const val PREFIX = "W,"
    private const val MAX_SAMPLES = 64

    fun isWaveform(line: String): Boolean = line.startsWith(PREFIX)

    /** Returns null for a malformed line. */
    fun parse(line: String, phoneTimestamp: Long): WaveformBatch? {
        if (!isWaveform(line)) return null
        val parts = line.substring(PREFIX.length).split(',')
        if (parts.size < 2 || parts.size > MAX_SAMPLES + 1) return null
        val seq = parts[0].trim().toIntOrNull() ?: return null
        val samples = IntArray(parts.size - 1)
        for (i in 1 until parts.size) {
            samples[i - 1] = parts[i].trim().toIntOrNull() ?: return null
        }
        return WaveformBatch(seq, samples, phoneTimestamp)
    }
}
