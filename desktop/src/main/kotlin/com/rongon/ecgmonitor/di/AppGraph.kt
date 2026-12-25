package com.rongon.ecgmonitor.di

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.rongon.ecgmonitor.data.db.AppDatabase
import com.rongon.ecgmonitor.data.repo.HistoryRepository
import com.rongon.ecgmonitor.data.repo.MonitorRepository
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.service.AlertNotifier
import com.rongon.ecgmonitor.transport.ble.BleScanner
import com.rongon.ecgmonitor.transport.ble.BleTransport
import com.rongon.ecgmonitor.transport.demo.DemoTransport
import com.rongon.ecgmonitor.ui.device.DeviceViewModel
import com.rongon.ecgmonitor.ui.history.HistoryViewModel
import com.rongon.ecgmonitor.ui.history.SessionDetailViewModel
import com.rongon.ecgmonitor.ui.live.LiveViewModel
import com.rongon.ecgmonitor.ui.settings.SettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Qualifier

/** Long-lived scope for work that must outlive screens (monitoring, storage). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

/** Creates and holds every app-wide object (Hilt does this on Android). Data is stored in [dataDir]. */
class AppGraph(dataDir: File) {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database: AppDatabase =
        Room.databaseBuilder<AppDatabase>(name = File(dataDir.apply { mkdirs() }, AppDatabase.NAME).absolutePath)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    val settings = SettingsRepository(
        PreferenceDataStoreFactory.create { File(dataDir, "settings.preferences_pb") },
    )
    val notifier = AlertNotifier()
    val history = HistoryRepository(database.sessionDao(), database.readingDao(), database.alertDao())
    val monitor = MonitorRepository(
        bleTransport = BleTransport(),
        demoTransport = DemoTransport(),
        settingsRepository = settings,
        sessionDao = database.sessionDao(),
        readingDao = database.readingDao(),
        alertDao = database.alertDao(),
        notifier = notifier,
        scope = scope,
    )
    private val scanner = BleScanner(scope)

    val viewModels: ViewModelProvider.Factory = viewModelFactory {
        initializer { LiveViewModel(monitor, settings) }
        initializer { DeviceViewModel(scanner, settings, monitor) }
        initializer { HistoryViewModel(history) }
        initializer { SessionDetailViewModel(createSavedStateHandle(), history) }
        initializer { SettingsViewModel(settings, history, monitor) }
    }

    /** Start-up housekeeping: ends sessions left open by a crash and removes old history. */
    suspend fun cleanUp() {
        database.sessionDao().closeOrphans(exceptId = NO_SESSION)
        val s = settings.current()
        if (s.monitoringActive) settings.update { it.copy(monitoringActive = false) }
        history.purgeOlderThan(s.retentionDays)
    }

    companion object {
        private const val NO_SESSION = -1L

        /** Set once in `main` before the first window opens. */
        lateinit var current: AppGraph
    }
}
