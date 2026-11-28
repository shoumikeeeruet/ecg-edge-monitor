package com.rongon.ecgmonitor.ui.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rongon.ecgmonitor.data.repo.MonitorRepository
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.domain.model.ScannedDevice
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.transport.ble.BleScanner
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ScanState(
    val scanning: Boolean = false,
    val devices: List<ScannedDevice> = emptyList(),
    val error: String? = null,
    val showAll: Boolean = false,
)

data class DeviceUiState(
    val transport: TransportType = TransportType.DEMO,
    val scenario: DemoScenario = DemoScenario.FULL_TOUR,
    val savedAddress: String? = null,
    val savedName: String? = null,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val isMonitoring: Boolean = false,
    val stats: LinkStats = LinkStats(),
    val scan: ScanState = ScanState(),
)

@HiltViewModel
class DeviceViewModel @Inject constructor(
    private val scanner: BleScanner,
    private val settings: SettingsRepository,
    private val repository: MonitorRepository,
) : ViewModel() {

    private val scan = MutableStateFlow(ScanState())
    private var scanJob: Job? = null

    val state: StateFlow<DeviceUiState> = combine(
        settings.settings,
        repository.connectionState,
        repository.isMonitoring,
        repository.linkStats,
        scan,
    ) { s, conn, monitoring, stats, scanState ->
        DeviceUiState(
            transport = s.transport,
            scenario = s.demoScenario,
            savedAddress = s.lastDeviceAddress,
            savedName = s.lastDeviceName,
            connection = conn,
            isMonitoring = monitoring,
            stats = stats,
            scan = scanState,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeviceUiState())

    val bluetoothEnabled: Boolean get() = scanner.isBluetoothEnabled()
    val bluetoothAvailable: Boolean get() = scanner.isBluetoothAvailable()

    fun startScan() {
        scanJob?.cancel()
        scan.update { it.copy(scanning = true, devices = emptyList(), error = null) }
        scanJob = viewModelScope.launch {
            val collector = launch {
                scanner.scan(scan.value.showAll)
                    .catch { e -> scan.update { it.copy(error = e.message, scanning = false) } }
                    .collect { list -> scan.update { it.copy(devices = list) } }
            }
            delay(SCAN_MS)
            collector.cancel()
            scan.update { it.copy(scanning = false) }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scan.update { it.copy(scanning = false) }
    }

    fun setShowAll(value: Boolean) {
        scan.update { it.copy(showAll = value) }
        if (scan.value.scanning) startScan()
    }

    fun select(device: ScannedDevice) {
        stopScan()
        viewModelScope.launch {
            settings.update {
                it.copy(lastDeviceAddress = device.address, lastDeviceName = device.name, transport = TransportType.BLE)
            }
        }
    }

    fun forget() {
        viewModelScope.launch { settings.update { it.copy(lastDeviceAddress = null, lastDeviceName = null) } }
    }

    fun setDemoMode(enabled: Boolean) {
        viewModelScope.launch {
            settings.update { it.copy(transport = if (enabled) TransportType.DEMO else TransportType.BLE) }
        }
    }

    fun setScenario(scenario: DemoScenario) {
        viewModelScope.launch { repository.setDemoScenario(scenario) }
    }

    override fun onCleared() {
        scanJob?.cancel()
    }

    private companion object {
        const val SCAN_MS = 15_000L
    }
}
