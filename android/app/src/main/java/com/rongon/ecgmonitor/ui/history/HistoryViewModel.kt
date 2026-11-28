package com.rongon.ecgmonitor.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.rongon.ecgmonitor.data.db.SessionWithCounts
import com.rongon.ecgmonitor.data.repo.HistoryRepository
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.domain.model.Session
import com.rongon.ecgmonitor.domain.model.SessionStats
import com.rongon.ecgmonitor.domain.model.StoredAlert
import com.rongon.ecgmonitor.domain.stats.SessionStatsCalculator
import com.rongon.ecgmonitor.ui.navigation.SessionDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Date range filter for History. */
enum class RangeFilter(val days: Int?) { DAY(1), WEEK(7), MONTH(30), ALL(null) }

data class HistoryFilters(
    val range: RangeFilter = RangeFilter.WEEK,
    val afOnly: Boolean = false,
    val hideBad: Boolean = false,
) {
    fun fromMillis(now: Long = System.currentTimeMillis()): Long = range.days?.let { now - it * 24L * 3_600_000L } ?: 0L
}

data class HistoryUiState(
    val filters: HistoryFilters = HistoryFilters(),
    val sessions: List<SessionWithCounts> = emptyList(),
    val readings: List<EcgReading> = emptyList(),
    val stats: SessionStats = SessionStats(),
    val loading: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: HistoryRepository,
) : ViewModel() {

    private val filters = MutableStateFlow(HistoryFilters())

    val state: StateFlow<HistoryUiState> = filters.flatMapLatest { f ->
        val from = f.fromMillis()
        combine(repository.sessions(from), repository.readingsSince(from)) { sessions, readings ->
            // "AF only": sessions that contain AF, and only valid AF readings in the timeline.
            val shownSessions = if (f.afOnly) sessions.filter { it.afCount > 0 } else sessions
            val shownReadings = readings.filter { r ->
                (!f.hideBad || r.isValid) && (!f.afOnly || (r.isValid && r.rhythm == RhythmLabel.AF))
            }
            HistoryUiState(
                filters = f,
                sessions = shownSessions,
                readings = shownReadings,
                stats = SessionStatsCalculator.compute(shownReadings),
                loading = false,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun setRange(range: RangeFilter) = filters.update { it.copy(range = range) }
    fun setAfOnly(value: Boolean) = filters.update { it.copy(afOnly = value) }
    fun setHideBad(value: Boolean) = filters.update { it.copy(hideBad = value) }

    suspend fun exportCsv(): String {
        val f = filters.value
        return repository.csvSince(f.fromMillis(), f.hideBad)
    }

    fun deleteAll() {
        viewModelScope.launch { repository.deleteAll() }
    }
}

data class SessionDetailUiState(
    val session: Session? = null,
    val readings: List<EcgReading> = emptyList(),
    val alerts: List<StoredAlert> = emptyList(),
    val stats: SessionStats = SessionStats(),
)

@HiltViewModel
class SessionDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: HistoryRepository,
) : ViewModel() {

    val sessionId: Long = savedStateHandle.toRoute<SessionDetailRoute>().sessionId

    val state: StateFlow<SessionDetailUiState> = combine(
        repository.session(sessionId),
        repository.readingsForSession(sessionId),
        repository.alertsForSession(sessionId),
    ) { session, readings, alerts ->
        SessionDetailUiState(
            session = session,
            readings = readings,
            alerts = alerts,
            stats = SessionStatsCalculator.compute(readings, session?.startTime, session?.endTime),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionDetailUiState())

    suspend fun exportCsv(): String = repository.csvForSession(sessionId)

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            onDone()
        }
    }
}
