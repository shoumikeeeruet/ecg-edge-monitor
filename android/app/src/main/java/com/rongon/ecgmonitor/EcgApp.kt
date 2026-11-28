package com.rongon.ecgmonitor

import android.app.Application
import com.rongon.ecgmonitor.data.repo.HistoryRepository
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.service.AlertNotifier
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class EcgApp : Application() {

    @Inject lateinit var notifier: AlertNotifier
    @Inject lateinit var history: HistoryRepository
    @Inject lateinit var settings: SettingsRepository

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        notifier.createChannels()
        // Auto-purge old history according to the retention setting.
        startupScope.launch {
            history.purgeOlderThan(settings.current().retentionDays)
        }
    }
}
