package com.rongon.ecgmonitor.service

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.data.repo.MonitorRepository
import com.rongon.ecgmonitor.data.repo.StartProblem
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.domain.model.ConnectionState
import com.rongon.ecgmonitor.domain.model.EcgReading
import com.rongon.ecgmonitor.domain.model.QualityLabel
import com.rongon.ecgmonitor.domain.model.RhythmLabel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground service (type connectedDevice) that keeps monitoring alive with the screen off.
 * It starts/stops [MonitorRepository] and keeps a status notification up to date.
 * The UI never talks to the service directly; it observes the repository.
 */
@AndroidEntryPoint
class MonitoringService : LifecycleService() {

    @Inject lateinit var repository: MonitorRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var notifier: AlertNotifier

    private var statusJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_STOP -> {
                lifecycleScope.launch {
                    repository.stop()
                    stopForegroundCompat()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            else -> {
                // ACTION_START, or a restart by the system after the process was killed (null intent).
                if (!goForeground()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                lifecycleScope.launch {
                    if (intent == null && !settings.current().monitoringActive) {
                        stopForegroundCompat()
                        stopSelf()
                        return@launch
                    }
                    val problem = repository.start()
                    if (problem == StartProblem.NO_DEVICE_SELECTED) {
                        settings.update { it.copy(monitoringActive = false) }
                        stopForegroundCompat()
                        stopSelf()
                        return@launch
                    }
                    observeStatus()
                }
            }
        }
        return START_STICKY
    }

    private fun goForeground(): Boolean {
        val notification = notifier.monitoringNotification(getString(R.string.status_starting))
        return try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            } else {
                0
            }
            ServiceCompat.startForeground(this, AlertNotifier.MONITORING_ID, notification, type)
            true
        } catch (e: Exception) {
            // E.g. ForegroundServiceStartNotAllowedException or a missing prerequisite permission.
            Log.w(TAG, "Could not start foreground service", e)
            false
        }
    }

    private fun observeStatus() {
        statusJob?.cancel()
        statusJob = lifecycleScope.launch {
            combine(repository.connectionState, repository.latest) { c, r -> statusText(c, r) }
                .distinctUntilChanged()
                .collect { notifier.updateMonitoring(it) }
        }
    }

    private fun statusText(c: ConnectionState, r: EcgReading?): String {
        val conn = when (c) {
            is ConnectionState.Connected -> getString(R.string.status_connected)
            ConnectionState.Connecting, ConnectionState.Scanning -> getString(R.string.status_connecting)
            ConnectionState.Disconnected -> getString(R.string.status_disconnected)
            is ConnectionState.Error -> getString(R.string.status_error, c.message)
        }
        if (c !is ConnectionState.Connected || r == null) return conn
        if (r.leadOff) return getString(R.string.status_fmt_lead_off, conn)
        val rhythm = when {
            !r.isValid -> getString(R.string.rhythm_unavailable)
            r.rhythm == RhythmLabel.NORMAL -> getString(R.string.rhythm_normal)
            r.rhythm == RhythmLabel.AF -> getString(R.string.rhythm_af_short)
            r.rhythm == RhythmLabel.OTHER -> getString(R.string.rhythm_other)
            else -> getString(R.string.rhythm_unknown)
        }
        val quality = when (r.quality) {
            QualityLabel.GOOD -> getString(R.string.quality_good)
            QualityLabel.USABLE -> getString(R.string.quality_usable)
            QualityLabel.BAD -> getString(R.string.quality_bad)
            QualityLabel.UNKNOWN -> getString(R.string.quality_unknown)
        }
        return getString(R.string.status_fmt, conn, rhythm, quality)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    companion object {
        private const val TAG = "MonitoringService"
        private const val ACTION_START = "com.rongon.ecgmonitor.START"
        private const val ACTION_STOP = "com.rongon.ecgmonitor.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitoringService::class.java).setAction(ACTION_START),
            )
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, MonitoringService::class.java).setAction(ACTION_STOP)

        fun stop(context: Context) {
            context.startService(stopIntent(context))
        }
    }
}
