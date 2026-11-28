package com.rongon.ecgmonitor.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.DemoScenario
import com.rongon.ecgmonitor.domain.model.TransportType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Light / dark / follow system. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Everything the user can configure. Stored in DataStore. */
data class AppSettings(
    val transport: TransportType = TransportType.DEMO,
    val demoScenario: DemoScenario = DemoScenario.FULL_TOUR,
    val lastDeviceAddress: String? = null,
    val lastDeviceName: String? = null,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val alerts: AlertSettings = AlertSettings(),
    val retentionDays: Int = 30,
    val disclaimerAccepted: Boolean = false,
    /** True while the user wants monitoring on; used to resume after process death. */
    val monitoringActive: Boolean = false,
)

/** Reads and writes [AppSettings]. */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    suspend fun current(): AppSettings = settings.first()

    /** Atomically changes settings. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs ->
            val new = transform(prefs.toSettings())
            prefs.write(new)
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        val a = d.alerts
        return AppSettings(
            transport = enumOr(this[K.TRANSPORT], d.transport),
            demoScenario = enumOr(this[K.SCENARIO], d.demoScenario),
            lastDeviceAddress = this[K.DEVICE_ADDRESS],
            lastDeviceName = this[K.DEVICE_NAME],
            theme = enumOr(this[K.THEME], d.theme),
            alerts = AlertSettings(
                afEnabled = this[K.AF_ENABLED] ?: a.afEnabled,
                afConsecutiveWindows = this[K.AF_WINDOWS] ?: a.afConsecutiveWindows,
                vBeatsEnabled = this[K.V_ENABLED] ?: a.vBeatsEnabled,
                vBeatsThreshold = this[K.V_THRESHOLD] ?: a.vBeatsThreshold,
                vBeatsWindowCount = this[K.V_WINDOWS] ?: a.vBeatsWindowCount,
                leadOffEnabled = this[K.LEAD_OFF_ENABLED] ?: a.leadOffEnabled,
                leadOffSeconds = this[K.LEAD_OFF_SECONDS] ?: a.leadOffSeconds,
                connectionLostEnabled = this[K.CONN_LOST_ENABLED] ?: a.connectionLostEnabled,
                poorSignalEnabled = this[K.POOR_ENABLED] ?: a.poorSignalEnabled,
                poorSignalSeconds = this[K.POOR_SECONDS] ?: a.poorSignalSeconds,
                cooldownMinutes = this[K.COOLDOWN] ?: a.cooldownMinutes,
                vibrate = this[K.VIBRATE] ?: a.vibrate,
                sound = this[K.SOUND] ?: a.sound,
            ),
            retentionDays = this[K.RETENTION] ?: d.retentionDays,
            disclaimerAccepted = this[K.DISCLAIMER] ?: d.disclaimerAccepted,
            monitoringActive = this[K.MONITORING] ?: d.monitoringActive,
        )
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: AppSettings) {
        this[K.TRANSPORT] = s.transport.name
        this[K.SCENARIO] = s.demoScenario.name
        if (s.lastDeviceAddress != null) this[K.DEVICE_ADDRESS] = s.lastDeviceAddress else remove(K.DEVICE_ADDRESS)
        if (s.lastDeviceName != null) this[K.DEVICE_NAME] = s.lastDeviceName else remove(K.DEVICE_NAME)
        this[K.THEME] = s.theme.name
        this[K.AF_ENABLED] = s.alerts.afEnabled
        this[K.AF_WINDOWS] = s.alerts.afConsecutiveWindows
        this[K.V_ENABLED] = s.alerts.vBeatsEnabled
        this[K.V_THRESHOLD] = s.alerts.vBeatsThreshold
        this[K.V_WINDOWS] = s.alerts.vBeatsWindowCount
        this[K.LEAD_OFF_ENABLED] = s.alerts.leadOffEnabled
        this[K.LEAD_OFF_SECONDS] = s.alerts.leadOffSeconds
        this[K.CONN_LOST_ENABLED] = s.alerts.connectionLostEnabled
        this[K.POOR_ENABLED] = s.alerts.poorSignalEnabled
        this[K.POOR_SECONDS] = s.alerts.poorSignalSeconds
        this[K.COOLDOWN] = s.alerts.cooldownMinutes
        this[K.VIBRATE] = s.alerts.vibrate
        this[K.SOUND] = s.alerts.sound
        this[K.RETENTION] = s.retentionDays
        this[K.DISCLAIMER] = s.disclaimerAccepted
        this[K.MONITORING] = s.monitoringActive
    }

    private inline fun <reified E : Enum<E>> enumOr(raw: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == raw } ?: default

    private object K {
        val TRANSPORT = stringPreferencesKey("transport")
        val SCENARIO = stringPreferencesKey("demo_scenario")
        val DEVICE_ADDRESS = stringPreferencesKey("device_address")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val THEME = stringPreferencesKey("theme")
        val AF_ENABLED = booleanPreferencesKey("af_enabled")
        val AF_WINDOWS = intPreferencesKey("af_windows")
        val V_ENABLED = booleanPreferencesKey("v_enabled")
        val V_THRESHOLD = intPreferencesKey("v_threshold")
        val V_WINDOWS = intPreferencesKey("v_windows")
        val LEAD_OFF_ENABLED = booleanPreferencesKey("lead_off_enabled")
        val LEAD_OFF_SECONDS = intPreferencesKey("lead_off_seconds")
        val CONN_LOST_ENABLED = booleanPreferencesKey("conn_lost_enabled")
        val POOR_ENABLED = booleanPreferencesKey("poor_enabled")
        val POOR_SECONDS = intPreferencesKey("poor_seconds")
        val COOLDOWN = intPreferencesKey("cooldown_minutes")
        val VIBRATE = booleanPreferencesKey("vibrate")
        val SOUND = booleanPreferencesKey("sound")
        val RETENTION = intPreferencesKey("retention_days")
        val DISCLAIMER = booleanPreferencesKey("disclaimer_accepted")
        val MONITORING = booleanPreferencesKey("monitoring_active")
    }
}
