package com.rongon.ecgmonitor.data.repo

import com.rongon.ecgmonitor.data.db.AlertDao
import com.rongon.ecgmonitor.data.db.AlertEntity
import com.rongon.ecgmonitor.data.db.ReadingDao
import com.rongon.ecgmonitor.data.db.SessionDao
import com.rongon.ecgmonitor.data.db.SessionEntity
import com.rongon.ecgmonitor.data.db.toEntity
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.di.ApplicationScope
import com.rongon.ecgmonitor.domain.alert.AlertEngine
import com.rongon.ecgmonitor.domain.model.AlertEvent
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.DeviceTarget
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.LinkStats
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.domain.model.WaveformBatch
import com.rongon.ecgmonitor.service.AlertNotifier
import com.rongon.ecgmonitor.transport.EcgTransport
import com.rongon.ecgmonitor.transport.ble.BleTransport
import com.rongon.ecgmonitor.transport.demo.DemoTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Running totals for the current session. */
data class SessionTotals(val n: Int = 0, val s: Int = 0, val v: Int = 0)

/** Why monitoring could not start. */
enum class StartProblem { NO_DEVICE_SELECTED }

/**
 * Owns the live monitoring pipeline: active transport -> readings -> storage + alert engine.
 * The foreground service calls [start]/[stop]; the UI only observes the exposed flows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MonitorRepository @Inject constructor(
    private val bleTransport: BleTransport,
    private val demoTransport: DemoTransport,
    private val settingsRepository: SettingsRepository,
    private val sessionDao: SessionDao,
    private val readingDao: ReadingDao,
    private val alertDao: AlertDao,
    private val notifier: AlertNotifier,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val activeTransport = MutableStateFlow<EcgTransport>(demoTransport)
    private val engine = AlertEngine()
    private var pipelineJob: Job? = null
    private var currentSessionId: Long? = null
    private var wasConnected = false

    val connectionState: StateFlow<ConnectionState> = activeTransport
        .flatMapLatest { it.connectionState }
        .stateIn(scope, SharingStarted.Eagerly, ConnectionState.Disconnected)

    val linkStats: StateFlow<LinkStats> = activeTransport
        .flatMapLatest { it.linkStats }
        .stateIn(scope, SharingStarted.Eagerly, LinkStats())

    /** Live ECG samples from the active transport (hot; only while collected). */
    val waveform: Flow<WaveformBatch> = activeTransport.flatMapLatest { it.waveform }

    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private val _activeType = MutableStateFlow(TransportType.DEMO)
    val activeType: StateFlow<TransportType> = _activeType.asStateFlow()

    private val _latest = MutableStateFlow<EcgReading?>(null)
    val latest: StateFlow<EcgReading?> = _latest.asStateFlow()

    /** Readings of the last 5 minutes (for the Live trend chart). */
    private val _recent = MutableStateFlow<List<EcgReading>>(emptyList())
    val recent: StateFlow<List<EcgReading>> = _recent.asStateFlow()

    private val _totals = MutableStateFlow(SessionTotals())
    val totals: StateFlow<SessionTotals> = _totals.asStateFlow()

    private val _afStreak = MutableStateFlow(0)
    val afStreak: StateFlow<Int> = _afStreak.asStateFlow()

    init {
        // Keep alert rules in sync with settings.
        scope.launch {
            settingsRepository.settings.collect { engine.updateSettings(it.alerts) }
        }
    }

    /** Starts monitoring with the transport chosen in settings. Returns a problem or null. */
    suspend fun start(): StartProblem? = mutex.withLock {
        if (_isMonitoring.value) return null
        val settings = settingsRepository.current()
        val target: DeviceTarget = when (settings.transport) {
            TransportType.DEMO -> DeviceTarget.Demo(settings.demoScenario)
            TransportType.BLE -> {
                val address = settings.lastDeviceAddress ?: return StartProblem.NO_DEVICE_SELECTED
                DeviceTarget.Ble(address, settings.lastDeviceName ?: "ECG-Monitor")
            }
        }
        val transport = if (settings.transport == TransportType.BLE) bleTransport else demoTransport
        _activeType.value = settings.transport
        activeTransport.value = transport

        val deviceName = when (target) {
            is DeviceTarget.Ble -> target.name
            is DeviceTarget.Demo -> "Demo (${target.scenario.name})"
        }
        val sessionId = sessionDao.insert(
            SessionEntity(startTime = System.currentTimeMillis(), deviceName = deviceName, transportType = settings.transport.name),
        )
        sessionDao.closeOrphans(exceptId = sessionId)
        currentSessionId = sessionId
        engine.reset()
        _latest.value = null
        _recent.value = emptyList()
        _totals.value = SessionTotals()
        _afStreak.value = 0
        wasConnected = false
        _isMonitoring.value = true
        settingsRepository.update { it.copy(monitoringActive = true) }

        pipelineJob?.cancel()
        pipelineJob = scope.launch {
            launch { transport.readings.collect { onReading(it) } }
            launch { transport.connectionState.collect { onConnectionState(it) } }
        }
        transport.connect(target)
        null
    }

    /** Stops monitoring and closes the session. */
    suspend fun stop() = mutex.withLock {
        if (!_isMonitoring.value) return@withLock
        _isMonitoring.value = false
        pipelineJob?.cancel()
        pipelineJob = null
        activeTransport.value.disconnect()
        currentSessionId?.let { sessionDao.setEnd(it, System.currentTimeMillis()) }
        currentSessionId = null
        settingsRepository.update { it.copy(monitoringActive = false) }
    }

    /** Changes the demo scenario; restarts the simulated stream if it is running. */
    suspend fun setDemoScenario(scenario: DemoScenario) {
        settingsRepository.update { it.copy(demoScenario = scenario) }
        if (_isMonitoring.value && activeTransport.value === demoTransport) {
            wasConnected = false // a scenario switch is not a lost connection
            demoTransport.connect(DeviceTarget.Demo(scenario))
        }
    }

    private suspend fun onReading(reading: EcgReading) {
        val sessionId = currentSessionId ?: return
        _latest.value = reading
        val cutoff = reading.phoneTimestamp - RECENT_WINDOW_MS
        _recent.update { list -> (list + reading).filter { it.phoneTimestamp >= cutoff } }
        _totals.update { t ->
            SessionTotals(t.n + (reading.nCount ?: 0), t.s + (reading.sCount ?: 0), t.v + (reading.vCount ?: 0))
        }
        readingDao.insert(reading.toEntity(sessionId))
        handle(engine.onReading(reading), sessionId)
        _afStreak.value = engine.currentAfStreak
    }

    private suspend fun onConnectionState(state: ConnectionState) {
        val sessionId = currentSessionId ?: return
        when (state) {
            is ConnectionState.Connected -> {
                wasConnected = true
                handle(engine.onConnected(), sessionId)
            }
            ConnectionState.Connecting, is ConnectionState.Error -> {
                if (wasConnected && _isMonitoring.value) {
                    wasConnected = false
                    handle(engine.onConnectionLost(), sessionId)
                }
            }
            else -> Unit
        }
    }

    private suspend fun handle(events: List<AlertEvent>, sessionId: Long) {
        val settings = settingsRepository.current()
        for (event in events) {
            when (event) {
                is AlertEvent.Raised -> {
                    val message = notifier.messageFor(event.type)
                    alertDao.insert(AlertEntity(sessionId = sessionId, timestamp = event.timestamp, type = event.type.name, message = message))
                    notifier.showAlert(event.type, settings.alerts)
                }
                is AlertEvent.Cleared -> notifier.cancelAlert(event.type)
            }
        }
    }

    private companion object {
        const val RECENT_WINDOW_MS = 5 * 60_000L
    }
}
