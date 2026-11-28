package com.rongon.ecgmonitor.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.data.settings.ThemeMode
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.util.Permissions
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onOpenAbout: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val monitoring by viewModel.isMonitoring.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    var showBatteryHelp by rememberSaveable { mutableStateOf(false) }
    val a = s.alerts

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Section(stringResource(R.string.set_connection)) {
            RadioRow(stringResource(R.string.transport_ble), s.transport == TransportType.BLE, !monitoring) {
                viewModel.setTransport(TransportType.BLE)
            }
            RadioRow(stringResource(R.string.transport_demo), s.transport == TransportType.DEMO, !monitoring) {
                viewModel.setTransport(TransportType.DEMO)
            }
            Text(stringResource(R.string.transport_wifi_later), style = MaterialTheme.typography.bodySmall)
            if (monitoring) Text(stringResource(R.string.stop_to_change), style = MaterialTheme.typography.labelSmall)
        }

        Section(stringResource(R.string.set_alerts)) {
            SwitchRow(stringResource(R.string.alert_af_rule, a.afConsecutiveWindows, a.afConsecutiveWindows * 5), a.afEnabled) { v ->
                viewModel.editAlerts { it.copy(afEnabled = v) }
            }
            IntSlider(stringResource(R.string.alert_af_windows), a.afConsecutiveWindows, 2..12) { v ->
                viewModel.editAlerts { it.copy(afConsecutiveWindows = v) }
            }
            SwitchRow(stringResource(R.string.alert_v_rule, a.vBeatsThreshold, a.vBeatsWindowCount), a.vBeatsEnabled) { v ->
                viewModel.editAlerts { it.copy(vBeatsEnabled = v) }
            }
            IntSlider(stringResource(R.string.alert_v_threshold), a.vBeatsThreshold, 1..30) { v ->
                viewModel.editAlerts { it.copy(vBeatsThreshold = v) }
            }
            SwitchRow(stringResource(R.string.alert_lead_off_rule, a.leadOffSeconds), a.leadOffEnabled) { v ->
                viewModel.editAlerts { it.copy(leadOffEnabled = v) }
            }
            SwitchRow(stringResource(R.string.alert_poor_rule, a.poorSignalSeconds), a.poorSignalEnabled) { v ->
                viewModel.editAlerts { it.copy(poorSignalEnabled = v) }
            }
            SwitchRow(stringResource(R.string.alert_conn_rule), a.connectionLostEnabled) { v ->
                viewModel.editAlerts { it.copy(connectionLostEnabled = v) }
            }
            IntSlider(stringResource(R.string.alert_cooldown), a.cooldownMinutes, 0..30) { v ->
                viewModel.editAlerts { it.copy(cooldownMinutes = v) }
            }
            SwitchRow(stringResource(R.string.alert_sound), a.sound) { v -> viewModel.editAlerts { it.copy(sound = v) } }
            SwitchRow(stringResource(R.string.alert_vibrate), a.vibrate) { v -> viewModel.editAlerts { it.copy(vibrate = v) } }
        }

        Section(stringResource(R.string.set_appearance)) {
            ThemeMode.entries.forEach { t ->
                RadioRow(stringResource(themeLabel(t)), s.theme == t) { viewModel.setTheme(t) }
            }
        }

        Section(stringResource(R.string.set_data)) {
            Text(stringResource(R.string.retention_label), style = MaterialTheme.typography.bodyMedium)
            listOf(7, 14, 30, 90, 365).forEach { d ->
                RadioRow(stringResource(R.string.retention_days, d), s.retentionDays == d) { viewModel.setRetention(d) }
            }
            OutlinedButton(onClick = { confirmClear = true }) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Text(stringResource(R.string.action_clear_data), Modifier.padding(start = 6.dp))
            }
        }

        Section(stringResource(R.string.set_battery)) {
            Text(stringResource(R.string.battery_short), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { showBatteryHelp = true }) {
                Icon(Icons.Filled.BatteryAlert, contentDescription = null)
                Text(stringResource(R.string.action_battery_help), Modifier.padding(start = 6.dp))
            }
        }

        OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Info, contentDescription = null)
            Text(stringResource(R.string.about_title), Modifier.padding(start = 6.dp))
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.confirm_delete_all_title)) },
            text = { Text(stringResource(R.string.confirm_delete_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearData()
                    confirmClear = false
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    if (showBatteryHelp) {
        AlertDialog(
            onDismissRequest = { showBatteryHelp = false },
            title = { Text(stringResource(R.string.battery_title)) },
            text = { Text(stringResource(R.string.battery_explain)) },
            confirmButton = {
                TextButton(onClick = {
                    showBatteryHelp = false
                    Permissions.openBatterySettings(context)
                }) { Text(stringResource(R.string.action_open_settings)) }
            },
            dismissButton = { TextButton(onClick = { showBatteryHelp = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun themeLabel(t: ThemeMode) = when (t) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(label, Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun IntSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Text(stringResource(R.string.slider_value, label, local.roundToInt()), style = MaterialTheme.typography.bodySmall)
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChange(local.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}
