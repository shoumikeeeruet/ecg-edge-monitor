package com.rongon.ecgmonitor.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rongon.ecgmonitor.data.repo.HistoryRepository
import com.rongon.ecgmonitor.data.repo.MonitorRepository
import com.rongon.ecgmonitor.data.settings.AppSettings
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.data.settings.ThemeMode
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.TransportType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val history: HistoryRepository,
    monitor: MonitorRepository,
) : ViewModel() {

    val state: StateFlow<AppSettings> =
        settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val isMonitoring: StateFlow<Boolean> = monitor.isMonitoring

    fun setTransport(t: TransportType) = edit { it.copy(transport = t) }
    fun setTheme(t: ThemeMode) = edit { it.copy(theme = t) }
    fun editAlerts(transform: (AlertSettings) -> AlertSettings) = edit { it.copy(alerts = transform(it.alerts)) }

    /** Changes the retention period and immediately removes older sessions. */
    fun setRetention(days: Int) {
        viewModelScope.launch {
            settings.update { it.copy(retentionDays = days) }
            history.purgeOlderThan(days)
        }
    }

    fun clearData() {
        viewModelScope.launch { history.deleteAll() }
    }

    private fun edit(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settings.update(transform) }
    }
}
