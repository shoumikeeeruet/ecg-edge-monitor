package com.rongon.ecgmonitor.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.domain.model.WAVEFORM_SAMPLE_RATE_HZ
import com.rongon.ecgmonitor.domain.model.WaveformBatch
import kotlinx.coroutines.flow.Flow

private const val WINDOW_SECONDS = 5
private const val WINDOW = WAVEFORM_SAMPLE_RATE_HZ * WINDOW_SECONDS // 625 points on screen
private const val PREBUFFER = WAVEFORM_SAMPLE_RATE_HZ / 3          // ~0.33 s jitter buffer
private const val MAX_BACKLOG = WAVEFORM_SAMPLE_RATE_HZ * 2         // drop if >2 s behind
private const val STALE_MS = 2_000L

/** Ring buffer of the samples currently on screen. Only touched on the main thread. */
private class EcgRing(val capacity: Int) {
    val data = FloatArray(capacity)
    var write = 0
    var count = 0
    fun push(v: Float) {
        data[write] = v
        write = (write + 1) % capacity
        if (count < capacity) count++
    }
    /** i = 0 is the oldest visible sample. */
    operator fun get(i: Int): Float = data[(write - count + i + capacity) % capacity]
}

/** Holds the play-out state between frames (not Compose state, so it does not recompose). */
private class Playout {
    val pending = ArrayDeque<Int>()
    var playing = false
    var carry = 0.0
    var lastFrameNanos = 0L
    var lastBatchMs = 0L
    var lo = -1f
    var hi = 1f
}

/**
 * Smooth scrolling live ECG (last 5 s). Batches arrive in bursts over BLE; they are queued and
 * played out at the real sample rate on every display frame, so the trace scrolls evenly.
 */
@Composable
fun LiveEcgCard(waveform: Flow<WaveformBatch>, modifier: Modifier = Modifier) {
    val ring = remember { EcgRing(WINDOW) }
    val play = remember { Playout() }
    var frame by remember { mutableLongStateOf(0L) }
    var stale by remember { mutableStateOf(true) }

    // Collect batches (resumes on the main thread, same as the frame loop below).
    LaunchedEffect(waveform) {
        waveform.collect { batch ->
            for (s in batch.samples) play.pending.addLast(s)
            while (play.pending.size > MAX_BACKLOG) play.pending.removeFirst()
            play.lastBatchMs = System.currentTimeMillis()
        }
    }

    // Play-out loop: one step per display frame.
    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos { now ->
                val dt = if (play.lastFrameNanos == 0L) 0.0 else (now - play.lastFrameNanos) / 1e9
                play.lastFrameNanos = now
                if (!play.playing && play.pending.size >= PREBUFFER) play.playing = true
                if (play.playing) {
                    // Speed up slightly when latency builds up, so we never drift behind.
                    val speed = when {
                        play.pending.size > WAVEFORM_SAMPLE_RATE_HZ -> 1.25
                        play.pending.size > PREBUFFER * 2 -> 1.05
                        else -> 1.0
                    }
                    play.carry += dt.coerceAtMost(0.25) * WAVEFORM_SAMPLE_RATE_HZ * speed
                    var n = play.carry.toInt()
                    play.carry -= n
                    var moved = false
                    while (n-- > 0 && play.pending.isNotEmpty()) {
                        ring.push(play.pending.removeFirst().toFloat())
                        moved = true
                    }
                    if (play.pending.isEmpty()) {
                        play.playing = false // underrun: wait for the next batch
                        play.carry = 0.0
                    }
                    if (moved) frame++
                }
                val isStale = System.currentTimeMillis() - play.lastBatchMs > STALE_MS
                if (isStale != stale) stale = isStale
            }
        }
    }

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val description = stringResource(R.string.live_ecg_description)
    val path = remember { Path() }

    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.card_live_ecg), style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .testTag("live_ecg_graph")
                        .semantics { contentDescription = description },
                ) {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = frame // read state so the canvas redraws on new samples
                    val w = size.width
                    val h = size.height
                    // Grid: vertical line every 0.2 s (ECG paper), 3 horizontal lines.
                    val step = w / (WINDOW_SECONDS * 5)
                    for (i in 0..WINDOW_SECONDS * 5) {
                        val x = i * step
                        drawLine(gridColor, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, h), strokeWidth = if (i % 5 == 0) 2f else 1f)
                    }
                    for (j in 1..3) {
                        val y = h * j / 4
                        drawLine(gridColor, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(w, y), strokeWidth = 1f)
                    }
                    val count = ring.count
                    if (count < 2) return@Canvas
                    // Auto-scale with smoothing so the trace does not jump.
                    var mn = Float.MAX_VALUE
                    var mx = -Float.MAX_VALUE
                    for (i in 0 until count) {
                        val v = ring[i]
                        if (v < mn) mn = v
                        if (v > mx) mx = v
                    }
                    if (mx - mn < 1f) { mx += 0.5f; mn -= 0.5f }
                    val pad = (mx - mn) * 0.1f
                    play.lo += ((mn - pad) - play.lo) * 0.1f
                    play.hi += ((mx + pad) - play.hi) * 0.1f
                    val range = (play.hi - play.lo).coerceAtLeast(1f)
                    val dx = w / (WINDOW - 1)
                    val x0 = w - (count - 1) * dx // newest sample sits on the right edge
                    path.reset()
                    for (i in 0 until count) {
                        val y = h - (ring[i] - play.lo) / range * h
                        val x = x0 + i * dx
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, lineColor, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                if (stale) {
                    Text(
                        stringResource(R.string.live_ecg_waiting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
