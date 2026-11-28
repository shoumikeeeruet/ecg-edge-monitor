package com.rongon.ecgmonitor.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.ui.theme.StateColors

/**
 * Two colour rows over time: signal quality (top) and rhythm (bottom).
 * One block per reading; grey rhythm blocks mean the reading was not trustworthy.
 */
@Composable
fun TrendStrip(
    readings: List<EcgReading>,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .semantics { contentDescription = description },
    ) {
        if (readings.isEmpty()) return@Canvas
        val gap = 2f
        val rowH = (size.height - gap) / 2f
        val w = size.width / readings.size
        readings.forEachIndexed { i, r ->
            val x = i * w
            drawRoundRect(qualityColorFor(r), Offset(x, 0f), Size((w - 1f).coerceAtLeast(1f), rowH), CornerRadius(3f))
            drawRoundRect(rhythmColorFor(r), Offset(x, rowH + gap), Size((w - 1f).coerceAtLeast(1f), rowH), CornerRadius(3f))
        }
    }
}

/** Donut chart for shares (e.g. rhythm distribution). */
@Composable
fun DonutChart(
    slices: List<Pair<Float, Color>>,
    description: String,
    modifier: Modifier = Modifier,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier = modifier.size(120.dp).semantics { contentDescription = description }) {
        val stroke = size.minDimension * 0.18f
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val total = slices.sumOf { it.first.toDouble() }.toFloat()
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (total <= 0f) return@Canvas
        var start = -90f
        for ((value, color) in slices) {
            val sweep = value / total * 360f
            if (sweep > 0f) drawArc(color, start, sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            start += sweep
        }
    }
}

/** Stacked N/S/V beat bars, one bar per reading. */
@Composable
fun BeatBars(
    readings: List<EcgReading>,
    description: String,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(80.dp)
            .semantics { contentDescription = description },
    ) {
        if (readings.isEmpty()) return@Canvas
        val maxTotal = readings.maxOf { (it.nCount ?: 0) + (it.sCount ?: 0) + (it.vCount ?: 0) }.coerceAtLeast(1)
        val w = size.width / readings.size
        readings.forEachIndexed { i, r ->
            var y = size.height
            for ((count, color) in listOf(r.nCount to StateColors.beatN, r.sCount to StateColors.beatS, r.vCount to StateColors.beatV)) {
                val h = (count ?: 0) / maxTotal.toFloat() * size.height
                if (h > 0f) {
                    drawRect(color, Offset(i * w, y - h), Size((w - 1f).coerceAtLeast(1f), h))
                    y -= h
                }
            }
        }
    }
}

/** Small legend row: coloured dot + text for each entry. */
@Composable
fun Legend(entries: List<Pair<Color, String>>, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((color, text) in entries) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(color, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text(text, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** Title + chart wrapper used on History screens. */
@Composable
fun ChartBlock(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}
