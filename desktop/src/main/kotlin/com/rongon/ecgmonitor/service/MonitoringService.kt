package com.rongon.ecgmonitor.service

import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.data.repo.StartProblem
import com.rongon.ecgmonitor.di.AppGraph
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import com.rongon.ecgmonitor.util.DesktopContext
import com.rongon.ecgmonitor.util.KeepAwake
import com.rongon.ecgmonitor.util.Strings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Starts and stops monitoring. Android needs a foreground service for this; on Windows the app
 * itself keeps running in the system tray, so this only drives the repository.
 */
@Suppress("UNUSED_PARAMETER")
object MonitoringService {

    fun start(context: DesktopContext) {
        val graph = AppGraph.current
        graph.scope.launch {
            if (graph.monitor.start() == StartProblem.NO_DEVICE_SELECTED) {
                graph.settings.update { it.copy(monitoringActive = false) }
            } else {
                KeepAwake.set(true)
            }
        }
    }

    fun stop(context: DesktopContext) {
        AppGraph.current.scope.launch { stopNow() }
    }

    suspend fun stopNow() {
        KeepAwake.set(false)
        AppGraph.current.monitor.stop()
    }

    /** Short status line for the tray icon (the Android status notification shows the same text). */
    fun status(graph: AppGraph): Flow<String?> =
        combine(graph.monitor.isMonitoring, graph.monitor.connectionState, graph.monitor.latest) { on, c, r ->
            if (on) statusText(c, r) else null
        }.distinctUntilChanged()

    private fun statusText(c: ConnectionState, r: EcgReading?): String {
        val conn = when (c) {
            is ConnectionState.Connected -> Strings.get(R.string.status_connected)
            ConnectionState.Connecting, ConnectionState.Scanning -> Strings.get(R.string.status_connecting)
            ConnectionState.Disconnected -> Strings.get(R.string.status_disconnected)
            is ConnectionState.Error -> Strings.get(R.string.status_error, c.message)
        }
        if (c !is ConnectionState.Connected || r == null) return conn
        if (r.leadOff) return Strings.get(R.string.status_fmt_lead_off, conn)
        val rhythm = when {
            !r.isValid -> R.string.rhythm_unavailable
            r.rhythm == RhythmLabel.NORMAL -> R.string.rhythm_normal
            r.rhythm == RhythmLabel.AF -> R.string.rhythm_af_short
            r.rhythm == RhythmLabel.OTHER -> R.string.rhythm_other
            else -> R.string.rhythm_unknown
        }
        val quality = when (r.quality) {
            QualityLabel.GOOD -> R.string.quality_good
            QualityLabel.USABLE -> R.string.quality_usable
            QualityLabel.BAD -> R.string.quality_bad
            QualityLabel.UNKNOWN -> R.string.quality_unknown
        }
        return Strings.get(R.string.status_fmt, conn, Strings.get(rhythm), Strings.get(quality))
    }
}
