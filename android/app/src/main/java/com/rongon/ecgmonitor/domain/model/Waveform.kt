package com.rongon.ecgmonitor.domain.model

/**
 * One batch of live ECG samples from the device (wire line `W,<seq>,<s1>,...,<sN>`).
 * Samples are band-pass filtered, int16, at [WAVEFORM_SAMPLE_RATE_HZ].
 */
class WaveformBatch(
    val seq: Int,
    val samples: IntArray,
    val phoneTimestamp: Long,
)

/** Sample rate of the live waveform stream (STM32 250 Hz decimated by 2). */
const val WAVEFORM_SAMPLE_RATE_HZ = 125
