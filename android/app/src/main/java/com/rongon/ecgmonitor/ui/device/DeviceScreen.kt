package com.rongon.ecgmonitor.ui.device

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.ui.common.PermissionCard
import com.rongon.ecgmonitor.ui.common.rememberHasPermissions
import com.rongon.ecgmonitor.util.Formats
import com.rongon.ecgmonitor.util.Permissions

@Composable
fun DeviceScreen(viewModel: DeviceViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var hasBle by rememberHasPermissions(Permissions.bluetooth)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Demo mode
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = state.transport == TransportType.DEMO,
                            role = Role.Switch,
                            enabled = !state.isMonitoring,
                            onValueChange = { viewModel.setDemoMode(it) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.demo_mode), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.demo_mode_desc), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = state.transport == TransportType.DEMO, onCheckedChange = null, enabled = !state.isMonitoring)
                }
                if (state.isMonitoring) {
                    Text(stringResource(R.string.stop_to_change), style = MaterialTheme.typography.labelSmall)
                }
                if (state.transport == TransportType.DEMO) {
                    HorizontalDivider()
                    Text(stringResource(R.string.demo_scenario), style = MaterialTheme.typography.titleSmall)
                    DemoScenario.entries.forEach { sc ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = state.scenario == sc, role = Role.RadioButton, onClick = { viewModel.setScenario(sc) })
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = state.scenario == sc, onClick = null)
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(stringResource(scenarioLabel(sc)))
                                Text(stringResource(scenarioDesc(sc)), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }

        // Real device
        if (state.transport == TransportType.BLE) {
            if (!viewModel.bluetoothAvailable) {
                Text(stringResource(R.string.ble_not_available))
            } else if (!hasBle) {
                PermissionCard(
                    title = stringResource(R.string.perm_ble_title),
                    rationale = stringResource(R.string.perm_ble_rationale),
                    permissions = Permissions.bluetooth,
                    onResult = { hasBle = it },
                )
            } else {
                SavedDeviceCard(state, onForget = viewModel::forget)
                ScanCard(
                    state = state,
                    bluetoothOn = viewModel.bluetoothEnabled,
                    onScan = viewModel::startScan,
                    onStop = viewModel::stopScan,
                    onShowAll = viewModel::setShowAll,
                    onSelect = viewModel::select,
                    onOpenBtSettings = { Permissions.openBluetoothSettings(context) },
                )
            }
        }

        LinkStatsCard(state)
    }
}

@Composable
private fun SavedDeviceCard(state: DeviceUiState, onForget: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.saved_device), style = MaterialTheme.typography.titleSmall)
            if (state.savedAddress == null) {
                Text(stringResource(R.string.no_saved_device))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(state.savedName ?: stringResource(R.string.unknown_device))
                        Text(state.savedAddress, style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = onForget, enabled = !state.isMonitoring) { Text(stringResource(R.string.action_forget)) }
                }
            }
        }
    }
}

@Composable
private fun ScanCard(
    state: DeviceUiState,
    bluetoothOn: Boolean,
    onScan: () -> Unit,
    onStop: () -> Unit,
    onShowAll: (Boolean) -> Unit,
    onSelect: (com.rongon.ecgmonitor.domain.model.ScannedDevice) -> Unit,
    onOpenBtSettings: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.scan_title), style = MaterialTheme.typography.titleSmall)
            if (!bluetoothOn) {
                Text(stringResource(R.string.ble_off))
                Button(onClick = onOpenBtSettings) { Text(stringResource(R.string.action_open_bt_settings)) }
                return@Column
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.scan.scanning) {
                    OutlinedButton(onClick = onStop) { Text(stringResource(R.string.action_stop_scan)) }
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    Button(onClick = onScan, enabled = !state.isMonitoring) {
                        Icon(Icons.Filled.BluetoothSearching, contentDescription = null)
                        Text(stringResource(R.string.action_scan), Modifier.padding(start = 6.dp))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().toggleable(value = state.scan.showAll, role = Role.Switch, onValueChange = onShowAll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.scan_show_all), Modifier.weight(1f))
                Switch(checked = state.scan.showAll, onCheckedChange = null)
            }
            state.scan.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!state.scan.scanning && state.scan.devices.isEmpty() && state.scan.error == null) {
                Text(stringResource(R.string.scan_hint), style = MaterialTheme.typography.bodySmall)
            }
            state.scan.devices.forEach { d ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !state.isMonitoring) { onSelect(d) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Bluetooth, contentDescription = null)
                    Column(Modifier.weight(1f)) {
                        Text(d.name)
                        Text(d.address, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(stringResource(R.string.rssi_value, d.rssi), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun LinkStatsCard(state: DeviceUiState) {
    val s = state.stats
    val dash = stringResource(R.string.dash)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.link_title), style = MaterialTheme.typography.titleSmall)
            Stat(stringResource(R.string.link_rssi), s.rssi?.let { stringResource(R.string.rssi_value, it) } ?: dash)
            Stat(stringResource(R.string.link_mtu), s.mtu?.toString() ?: dash)
            Stat(stringResource(R.string.link_last_seen), s.lastSeen?.let { Formats.time(it) } ?: dash)
            Stat(stringResource(R.string.link_frames), s.frames.toString())
            Stat(stringResource(R.string.link_bad_frames), s.parseErrors.toString())
            Stat(stringResource(R.string.link_gaps), s.seqGaps.toString())
            Stat(stringResource(R.string.link_fw), s.firmwareVersion?.toString() ?: dash)
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun scenarioLabel(s: DemoScenario) = when (s) {
    DemoScenario.FULL_TOUR -> R.string.scenario_tour
    DemoScenario.NORMAL -> R.string.scenario_normal
    DemoScenario.AF_EPISODE -> R.string.scenario_af
    DemoScenario.NOISY -> R.string.scenario_noisy
    DemoScenario.LEAD_OFF -> R.string.scenario_lead_off
}

private fun scenarioDesc(s: DemoScenario) = when (s) {
    DemoScenario.FULL_TOUR -> R.string.scenario_tour_desc
    DemoScenario.NORMAL -> R.string.scenario_normal_desc
    DemoScenario.AF_EPISODE -> R.string.scenario_af_desc
    DemoScenario.NOISY -> R.string.scenario_noisy_desc
    DemoScenario.LEAD_OFF -> R.string.scenario_lead_off_desc
}
