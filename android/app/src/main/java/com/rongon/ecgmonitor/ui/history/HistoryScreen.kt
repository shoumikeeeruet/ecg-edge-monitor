package com.rongon.ecgmonitor.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.rongon.ecgmonitor.data.db.SessionWithCounts
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.SessionStats
import com.rongon.ecgmonitor.ui.common.BeatBars
import com.rongon.ecgmonitor.ui.common.ChartBlock
import com.rongon.ecgmonitor.ui.common.DonutChart
import com.rongon.ecgmonitor.ui.common.Legend
import com.rongon.ecgmonitor.ui.common.TrendStrip
import com.rongon.ecgmonitor.ui.theme.StateColors
import com.rongon.ecgmonitor.util.Formats
import com.rongon.ecgmonitor.util.Share
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(onOpenSession: (Long) -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    val chooserTitle = stringResource(R.string.export_chooser)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RangeFilter.entries.forEach { r ->
                    FilterChip(
                        selected = state.filters.range == r,
                        onClick = { viewModel.setRange(r) },
                        label = { Text(stringResource(rangeLabel(r))) },
                    )
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.filters.afOnly,
                    onClick = { viewModel.setAfOnly(!state.filters.afOnly) },
                    label = { Text(stringResource(R.string.filter_af_only)) },
                )
                FilterChip(
                    selected = state.filters.hideBad,
                    onClick = { viewModel.setHideBad(!state.filters.hideBad) },
                    label = { Text(stringResource(R.string.filter_hide_bad)) },
                )
            }
        }
        item { SummaryCharts(state.readings, state.stats) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { scope.launch { Share.shareCsv(context, "ecg_history", viewModel.exportCsv(), chooserTitle) } },
                    enabled = state.readings.isNotEmpty(),
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null)
                    Text(stringResource(R.string.action_export_csv), Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onClick = { confirmDeleteAll = true }, enabled = state.sessions.isNotEmpty()) {
                    Icon(Icons.Filled.DeleteForever, contentDescription = null)
                    Text(stringResource(R.string.action_delete_all), Modifier.padding(start = 6.dp))
                }
            }
        }
        item { Text(stringResource(R.string.history_sessions), style = MaterialTheme.typography.titleMedium) }
        if (!state.loading && state.sessions.isEmpty()) {
            item { EmptyHistory() }
        }
        items(state.sessions, key = { it.session.id }) { s -> SessionRow(s) { onOpenSession(s.session.id) } }
    }

    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.confirm_delete_all_title)) },
            text = { Text(stringResource(R.string.confirm_delete_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAll()
                    confirmDeleteAll = false
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun rangeLabel(r: RangeFilter) = when (r) {
    RangeFilter.DAY -> R.string.range_day
    RangeFilter.WEEK -> R.string.range_week
    RangeFilter.MONTH -> R.string.range_month
    RangeFilter.ALL -> R.string.range_all
}

@Composable
private fun EmptyHistory() {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.History, contentDescription = null)
            Text(stringResource(R.string.history_empty))
        }
    }
}

@Composable
private fun SessionRow(s: SessionWithCounts, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(Formats.dateTime(s.session.startTime), style = MaterialTheme.typography.titleSmall)
                Text(s.session.deviceName, style = MaterialTheme.typography.bodySmall)
                val duration = s.session.endTime?.let { Formats.duration(it - s.session.startTime) }
                    ?: stringResource(R.string.session_running)
                Text(
                    stringResource(R.string.session_row_summary, duration, s.readingCount, s.afCount, s.badCount),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = stringResource(R.string.cd_open_session))
        }
    }
}

/** Rhythm donut + quality/rhythm timeline + beat bars. Shared by History and Session detail. */
@Composable
fun SummaryCharts(readings: List<EcgReading>, stats: SessionStats) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (readings.isEmpty()) {
                Text(stringResource(R.string.history_no_readings))
                return@Column
            }
            ChartBlock(stringResource(R.string.chart_rhythm_distribution)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val desc = stringResource(
                        R.string.chart_rhythm_cd,
                        Formats.percent(stats.normalPercent),
                        Formats.percent(stats.afPercent),
                        Formats.percent(stats.otherPercent),
                    )
                    DonutChart(
                        listOf(
                            stats.normalPercent to StateColors.normal,
                            stats.afPercent to StateColors.af,
                            stats.otherPercent to StateColors.other,
                        ),
                        desc,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.pct_normal, Formats.percent(stats.normalPercent)), color = StateColors.normal)
                        Text(stringResource(R.string.pct_af, Formats.percent(stats.afPercent)), color = StateColors.af)
                        Text(stringResource(R.string.pct_other, Formats.percent(stats.otherPercent)), color = StateColors.other)
                        Text(stringResource(R.string.pct_note), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            val sample = remember(readings) { downsample(readings, 300) }
            ChartBlock(stringResource(R.string.chart_quality_rhythm)) {
                TrendStrip(sample, stringResource(R.string.trend_description))
                Text(stringResource(R.string.trend_rows), style = MaterialTheme.typography.labelSmall)
            }
            ChartBlock(stringResource(R.string.chart_beats)) {
                BeatBars(sample, stringResource(R.string.chart_beats_cd, stats.totalN, stats.totalS, stats.totalV))
                Legend(
                    listOf(
                        StateColors.beatN to stringResource(R.string.beat_n),
                        StateColors.beatS to stringResource(R.string.beat_s),
                        StateColors.beatV to stringResource(R.string.beat_v),
                    ),
                )
            }
        }
    }
}

/** Keeps charts fast for long ranges: picks at most [max] evenly spaced readings. */
private fun downsample(list: List<EcgReading>, max: Int): List<EcgReading> {
    if (list.size <= max) return list
    val step = list.size.toDouble() / max
    return List(max) { i -> list[(i * step).toInt()] }
}
