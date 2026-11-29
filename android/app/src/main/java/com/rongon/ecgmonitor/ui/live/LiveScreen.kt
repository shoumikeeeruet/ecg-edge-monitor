package com.rongon.ecgmonitor.ui.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.data.repo.SessionTotals
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.domain.model.WaveformBatch
import kotlinx.coroutines.flow.Flow
import com.rongon.ecgmonitor.service.MonitoringService
import com.rongon.ecgmonitor.ui.common.Legend
import com.rongon.ecgmonitor.ui.common.PermissionCard
import com.rongon.ecgmonitor.ui.common.StateStyle
import com.rongon.ecgmonitor.ui.common.TrendStrip
import com.rongon.ecgmonitor.ui.common.qualityStyle
import com.rongon.ecgmonitor.ui.common.rememberHasPermissions
import com.rongon.ecgmonitor.ui.common.rhythmStyle
import com.rongon.ecgmonitor.ui.theme.EcgTheme
import com.rongon.ecgmonitor.ui.theme.StateColors
import com.rongon.ecgmonitor.util.Permissions

/** Live (home) screen: wiring to the ViewModel and permissions. */
@Composable
fun LiveScreen(onOpenDevice: () -> Unit, viewModel: LiveViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasBle by rememberHasPermissions(Permissions.bluetooth)
    var hasNotif by rememberHasPermissions(Permissions.notifications)
    var notifDismissed by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.transport == TransportType.BLE && !hasBle) {
            PermissionCard(
                title = stringResource(R.string.perm_ble_title),
                rationale = stringResource(R.string.perm_ble_rationale),
                permissions = Permissions.bluetooth,
                onResult = { hasBle = it },
            )
        }
        if (!hasNotif && !notifDismissed) {
            PermissionCard(
                title = stringResource(R.string.perm_notif_title),
                rationale = stringResource(R.string.perm_notif_rationale),
                permissions = Permissions.notifications,
                onResult = { granted ->
                    hasNotif = granted
                    if (!granted) notifDismissed = true
                },
            )
        }
        LiveContent(
            state = state,
            canStart = state.transport == TransportType.DEMO || (hasBle && state.hasDevice),
            onStart = { MonitoringService.start(context) },
            onStop = { MonitoringService.stop(context) },
            onChooseDevice = onOpenDevice,
            waveform = viewModel.waveform,
        )
    }
}

/** Stateless Live content, used by previews and UI tests. */
@Composable
fun LiveContent(
    state: LiveUiState,
    canStart: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onChooseDevice: () -> Unit,
    waveform: Flow<WaveformBatch>? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ConnectionBar(state, canStart, onStart, onStop)
        if (state.transport == TransportType.BLE && !state.hasDevice && !state.isMonitoring) {
            InfoCard(Icons.Filled.Bluetooth, stringResource(R.string.live_choose_device)) {
                FilledTonalButton(onClick = onChooseDevice) { Text(stringResource(R.string.action_choose_device)) }
            }
        }
        if (waveform != null && state.isMonitoring && state.connection is ConnectionState.Connected) {
            LiveEcgCard(waveform)
        }
        val latest = state.latest
        when {
            !state.isMonitoring -> InfoCard(Icons.Filled.Info, stringResource(R.string.live_idle_hint))
            latest == null || state.noData -> InfoCard(
                Icons.Filled.HourglassEmpty,
                if (state.connection is ConnectionState.Connected) stringResource(R.string.live_no_data) else stringResource(R.string.live_waiting),
            )
        }
        if (latest != null && state.isMonitoring) {
            UpdatedText(state.secondsSinceUpdate)
            if (latest.leadOff) {
                Banner(StateColors.bad, Icons.Filled.LinkOff, stringResource(R.string.banner_lead_off), Modifier.testTag("banner_lead_off"))
            } else if (latest.quality == QualityLabel.BAD) {
                Banner(StateColors.bad, Icons.Filled.Warning, stringResource(R.string.banner_bad_signal), Modifier.testTag("banner_bad"))
            }
            SignalTrustCard(latest)
            RhythmCard(latest, state.afStreak, state.afWindowsNeeded)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HeartRateCard(latest, Modifier.weight(1f))
                BeatsCard(latest, state.totals, Modifier.weight(1.4f))
            }
            TrendCard(state.recent)
        }
        Text(
            stringResource(R.string.disclaimer_short),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ConnectionBar(state: LiveUiState, canStart: Boolean, onStart: () -> Unit, onStop: () -> Unit) {
    val (icon, text, color) = when (val c = state.connection) {
        is ConnectionState.Connected -> Triple(
            if (c.isDemo) Icons.Filled.Science else Icons.Filled.BluetoothConnected,
            if (c.isDemo) stringResource(R.string.conn_demo) else stringResource(R.string.conn_connected, c.deviceName),
            StateColors.good,
        )
        ConnectionState.Connecting, ConnectionState.Scanning ->
            Triple(Icons.Filled.Bluetooth, stringResource(R.string.conn_connecting), StateColors.usable)
        ConnectionState.Disconnected ->
            Triple(Icons.Filled.BluetoothDisabled, stringResource(R.string.conn_disconnected), StateColors.neutral)
        is ConnectionState.Error ->
            Triple(Icons.Filled.Warning, stringResource(R.string.conn_error, c.message), StateColors.bad)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        AssistChip(
            onClick = {},
            label = { Text(text, maxLines = 2) },
            leadingIcon = { Icon(icon, contentDescription = null, tint = color) },
            colors = AssistChipDefaults.assistChipColors(),
            modifier = Modifier.weight(1f, fill = false),
        )
        if (state.isMonitoring) {
            Button(onClick = onStop, modifier = Modifier.testTag("stop_button")) {
                Icon(Icons.Filled.Stop, contentDescription = null)
                Text(stringResource(R.string.action_stop), Modifier.padding(start = 4.dp))
            }
        } else {
            Button(onClick = onStart, enabled = canStart, modifier = Modifier.testTag("start_button")) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(stringResource(R.string.action_start), Modifier.padding(start = 4.dp))
            }
        }
    }
}

@Composable
private fun UpdatedText(seconds: Long?) {
    Text(
        if (seconds == null) "" else stringResource(R.string.live_updated, seconds),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Banner(color: Color, icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color, contentColor = Color.White),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InfoCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, action: @Composable (() -> Unit)? = null) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, contentDescription = null)
                Text(text, style = MaterialTheme.typography.bodyLarge)
            }
            action?.invoke()
        }
    }
}

@Composable
private fun StateRow(style: StateStyle, text: String, big: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(if (big) 40.dp else 24.dp))
        Text(
            text,
            style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = style.color,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

@Composable
private fun SignalTrustCard(r: EcgReading) {
    val style = qualityStyle(r.quality, r.leadOff)
    Card(
        Modifier.fillMaxWidth().testTag("signal_card"),
        colors = CardDefaults.cardColors(containerColor = style.color.copy(alpha = 0.12f)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.card_signal))
            StateRow(style, stringResource(style.label))
            val explain = when {
                r.leadOff -> R.string.signal_explain_lead_off
                r.quality == QualityLabel.GOOD -> R.string.signal_explain_good
                r.quality == QualityLabel.USABLE -> R.string.signal_explain_usable
                r.quality == QualityLabel.BAD -> R.string.signal_explain_bad
                else -> R.string.signal_explain_unknown
            }
            Text(stringResource(explain), style = MaterialTheme.typography.bodyMedium)
            r.qualityConf?.takeIf { !r.leadOff }?.let {
                Text(stringResource(R.string.confidence, (it * 100).toInt()), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun RhythmCard(r: EcgReading, streak: Int, needed: Int) {
    Card(Modifier.fillMaxWidth().testTag("rhythm_card")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.card_rhythm))
            if (!r.isValid) {
                StateRow(StateStyle(StateColors.neutral, Icons.Filled.Info, R.string.rhythm_unavailable), stringResource(R.string.rhythm_unavailable))
                Text(stringResource(R.string.rhythm_explain_unavailable), style = MaterialTheme.typography.bodyMedium)
            } else {
                val style = rhythmStyle(r.rhythm)
                StateRow(style, stringResource(style.label))
                val explain = when (r.rhythm) {
                    RhythmLabel.NORMAL -> R.string.rhythm_explain_normal
                    RhythmLabel.AF -> R.string.rhythm_explain_af
                    RhythmLabel.OTHER -> R.string.rhythm_explain_other
                    RhythmLabel.UNKNOWN -> R.string.rhythm_explain_unknown
                }
                Text(stringResource(explain), style = MaterialTheme.typography.bodyMedium)
                r.rhythmConf?.let {
                    Text(stringResource(R.string.confidence, (it * 100).toInt()), style = MaterialTheme.typography.labelMedium)
                }
                if (r.rhythm == RhythmLabel.AF) {
                    Text(stringResource(R.string.af_streak, streak, needed), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun HeartRateCard(r: EcgReading, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle(stringResource(R.string.card_hr))
            val hr = r.hr?.takeIf { !r.leadOff }
            Text(
                hr?.toString() ?: stringResource(R.string.dash),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(stringResource(R.string.bpm), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun BeatsCard(r: EcgReading, totals: SessionTotals, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionTitle(stringResource(R.string.card_beats))
            BeatLine(stringResource(R.string.beat_n), r.nCount, totals.n, StateColors.beatN)
            BeatLine(stringResource(R.string.beat_s), r.sCount, totals.s, StateColors.beatS)
            BeatLine(stringResource(R.string.beat_v), r.vCount, totals.v, StateColors.beatV)
            Text(stringResource(R.string.beats_note), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BeatLine(label: String, now: Int?, total: Int, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = color, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.beats_value, now?.toString() ?: stringResource(R.string.dash), total))
    }
}

@Composable
private fun TrendCard(recent: List<EcgReading>) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.card_trend))
            TrendStrip(recent, stringResource(R.string.trend_description))
            Text(stringResource(R.string.trend_rows), style = MaterialTheme.typography.labelSmall)
            Legend(
                listOf(
                    StateColors.good to stringResource(R.string.quality_good),
                    StateColors.usable to stringResource(R.string.quality_usable),
                    StateColors.bad to stringResource(R.string.quality_bad),
                ),
            )
            Legend(
                listOf(
                    StateColors.normal to stringResource(R.string.rhythm_normal),
                    StateColors.af to stringResource(R.string.rhythm_af_short),
                    StateColors.other to stringResource(R.string.rhythm_other),
                    StateColors.neutral to stringResource(R.string.rhythm_unavailable),
                ),
            )
        }
    }
}

// ---------- Previews for every state ----------

internal fun sampleReading(
    quality: QualityLabel = QualityLabel.GOOD,
    rhythm: RhythmLabel = RhythmLabel.NORMAL,
    leadOff: Boolean = false,
) = EcgReading(
    phoneTimestamp = 0L,
    leadOff = leadOff,
    quality = quality,
    qualityConf = 0.95f,
    rhythm = rhythm,
    rhythmConf = 0.88f,
    nCount = 6,
    sCount = 0,
    vCount = 1,
    hr = if (rhythm == RhythmLabel.AF) 112 else 72,
)

internal fun sampleState(reading: EcgReading?, connected: Boolean = true) = LiveUiState(
    connection = if (connected) ConnectionState.Connected("ECG-Monitor") else ConnectionState.Disconnected,
    isMonitoring = connected,
    transport = TransportType.BLE,
    latest = reading,
    secondsSinceUpdate = 2,
    recent = List(30) { i ->
        sampleReading(
            quality = if (i in 12..15) QualityLabel.BAD else QualityLabel.GOOD,
            rhythm = if (i > 20) RhythmLabel.AF else RhythmLabel.NORMAL,
        )
    },
    totals = SessionTotals(240, 3, 12),
    hasDevice = true,
    afStreak = if (reading?.rhythm == RhythmLabel.AF) 3 else 0,
)

@Composable
private fun PreviewBox(state: LiveUiState) {
    EcgTheme {
        androidx.compose.material3.Surface {
            Column(Modifier.padding(16.dp)) {
                LiveContent(state, canStart = true, onStart = {}, onStop = {}, onChooseDevice = {})
            }
        }
    }
}

@Preview(name = "Good", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewGood() = PreviewBox(sampleState(sampleReading()))

@Preview(name = "Usable", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewUsable() = PreviewBox(sampleState(sampleReading(quality = QualityLabel.USABLE)))

@Preview(name = "Bad", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewBad() = PreviewBox(sampleState(sampleReading(quality = QualityLabel.BAD)))

@Preview(name = "Lead-off", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewLeadOff() = PreviewBox(sampleState(sampleReading(quality = QualityLabel.BAD, leadOff = true)))

@Preview(name = "AF", showBackground = true, heightDp = 1100)
@Composable
private fun PreviewAf() = PreviewBox(sampleState(sampleReading(rhythm = RhythmLabel.AF)))

@Preview(name = "Disconnected", showBackground = true)
@Composable
private fun PreviewDisconnected() = PreviewBox(sampleState(null, connected = false))
