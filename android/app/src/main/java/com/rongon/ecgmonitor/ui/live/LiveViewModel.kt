package com.rongon.ecgmonitor.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rongon.ecgmonitor.data.repo.MonitorRepository
import com.rongon.ecgmonitor.data.repo.SessionTotals
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.TransportType
import com.rongon.ecgmonitor.domain.model.WaveformBatch
import kotlinx.coroutines.flow.Flow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Everything the Live screen shows. */
data class LiveUiState(
    val connection: ConnectionState = ConnectionState.Disconnected,
    val isMonitoring: Boolean = false,
    val transport: TransportType = TransportType.DEMO,
    val latest: EcgReading? = null,
    val secondsSinceUpdate: Long? = null,
    val recent: List<EcgReading> = emptyList(),
    val totals: SessionTotals = SessionTotals(),
    val hasDevice: Boolean = false,
    val afStreak: Int = 0,
    val afWindowsNeeded: Int = 3,
) {
    /** True when connected but nothing arrived for 15 s. */
    val noData: Boolean
        get() = isMonitoring && connection is ConnectionState.Connected &&
            (secondsSinceUpdate == null || secondsSinceUpdate > NO_DATA_SECONDS)

    companion object {
        const val NO_DATA_SECONDS = 15L
    }
}

@HiltViewModel
class LiveViewModel @Inject constructor(
    repository: MonitorRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    /** Live ECG samples for the scrolling graph. */
    val waveform: Flow<WaveformBatch> = repository.waveform

    private val ticker = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000)
        }
    }

    private val live = combine(
        repository.connectionState,
        repository.isMonitoring,
        repository.latest,
        repository.recent,
        repository.totals,
    ) { connection, monitoring, latest, recent, totals ->
        LiveUiState(connection = connection, isMonitoring = monitoring, latest = latest, recent = recent, totals = totals)
    }

    val state: StateFlow<LiveUiState> = combine(
        live,
        settingsRepository.settings,
        repository.activeType,
        repository.afStreak,
        ticker,
    ) { s, settings, activeType, streak, now ->
        val type = if (s.isMonitoring) activeType else settings.transport
        s.copy(
            transport = type,
            hasDevice = settings.lastDeviceAddress != null,
            secondsSinceUpdate = s.latest?.let { ((now - it.phoneTimestamp) / 1000).coerceAtLeast(0) },
            afStreak = streak,
            afWindowsNeeded = settings.alerts.afConsecutiveWindows,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveUiState())
}
