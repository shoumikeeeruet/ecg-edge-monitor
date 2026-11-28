package com.rongon.ecgmonitor.ui.common

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.ui.theme.StateColors

/** Visual description of a state: colour + icon + text, for accessibility. */
data class StateStyle(val color: Color, val icon: ImageVector, @StringRes val label: Int)

fun qualityStyle(q: QualityLabel, leadOff: Boolean = false): StateStyle = when {
    leadOff -> StateStyle(StateColors.bad, Icons.Filled.LinkOff, R.string.quality_lead_off)
    q == QualityLabel.GOOD -> StateStyle(StateColors.good, Icons.Filled.CheckCircle, R.string.quality_good)
    q == QualityLabel.USABLE -> StateStyle(StateColors.usable, Icons.Filled.Warning, R.string.quality_usable)
    q == QualityLabel.BAD -> StateStyle(StateColors.bad, Icons.Filled.Error, R.string.quality_bad)
    else -> StateStyle(StateColors.neutral, Icons.Filled.HelpOutline, R.string.quality_unknown)
}

fun rhythmStyle(r: RhythmLabel): StateStyle = when (r) {
    RhythmLabel.NORMAL -> StateStyle(StateColors.normal, Icons.Filled.Favorite, R.string.rhythm_normal)
    RhythmLabel.AF -> StateStyle(StateColors.af, Icons.Filled.MonitorHeart, R.string.rhythm_af)
    RhythmLabel.OTHER -> StateStyle(StateColors.other, Icons.Filled.MonitorHeart, R.string.rhythm_other)
    RhythmLabel.UNKNOWN -> StateStyle(StateColors.neutral, Icons.Filled.HelpOutline, R.string.rhythm_unknown)
}

/** Colour of one reading on the rhythm row of a trend chart (grey when not trustworthy). */
fun rhythmColorFor(r: EcgReading): Color = if (!r.isValid) StateColors.neutral else rhythmStyle(r.rhythm).color

fun qualityColorFor(r: EcgReading): Color = qualityStyle(r.quality, r.leadOff).color
