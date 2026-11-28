package com.rongon.ecgmonitor.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.domain.model.SessionStats
import com.rongon.ecgmonitor.util.Formats
import com.rongon.ecgmonitor.util.Share
import kotlinx.coroutines.launch

@Composable
fun SessionDetailScreen(onDeleted: () -> Unit, viewModel: SessionDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val chooserTitle = stringResource(R.string.export_chooser)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val session = state.session
        if (session == null) {
            Text(stringResource(R.string.session_not_found))
            return@Column
        }
        Text(Formats.dateTime(session.startTime), style = MaterialTheme.typography.titleLarge)
        Text(session.deviceName, style = MaterialTheme.typography.bodyMedium)
        StatsCard(state.stats)
        SummaryCharts(state.readings, state.stats)
        if (state.alerts.isNotEmpty()) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.session_alerts), style = MaterialTheme.typography.titleSmall)
                    state.alerts.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                            Column {
                                Text(Formats.time(a.timestamp), style = MaterialTheme.typography.labelMedium)
                                Text(a.message, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { scope.launch { Share.shareCsv(context, "ecg_session_${session.id}", viewModel.exportCsv(), chooserTitle) } },
                enabled = state.readings.isNotEmpty(),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null)
                Text(stringResource(R.string.action_export_csv), Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = null)
                Text(stringResource(R.string.action_delete), Modifier.padding(start = 6.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.confirm_delete_session_title)) },
            text = { Text(stringResource(R.string.confirm_delete_session_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete(onDeleted)
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun StatsCard(s: SessionStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.session_summary), style = MaterialTheme.typography.titleSmall)
            StatLine(stringResource(R.string.stat_duration), Formats.duration(s.durationMs))
            StatLine(stringResource(R.string.stat_readings), s.readingCount.toString())
            HorizontalDivider()
            StatLine(stringResource(R.string.stat_normal), Formats.percent(s.normalPercent))
            StatLine(stringResource(R.string.stat_af), Formats.percent(s.afPercent))
            StatLine(stringResource(R.string.stat_other), Formats.percent(s.otherPercent))
            StatLine(stringResource(R.string.stat_af_episodes), s.afEpisodes.toString())
            StatLine(stringResource(R.string.stat_longest_af), Formats.duration(s.longestAfMs))
            HorizontalDivider()
            StatLine(stringResource(R.string.stat_beats), "${s.totalN} / ${s.totalS} / ${s.totalV}")
            StatLine(stringResource(R.string.stat_bad), Formats.percent(s.badQualityPercent))
            StatLine(stringResource(R.string.stat_lead_off), Formats.percent(s.leadOffPercent))
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
