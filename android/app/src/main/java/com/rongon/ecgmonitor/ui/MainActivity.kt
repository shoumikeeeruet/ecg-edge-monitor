package com.rongon.ecgmonitor.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.rongon.ecgmonitor.data.settings.AppSettings
import com.rongon.ecgmonitor.data.settings.SettingsRepository
import com.rongon.ecgmonitor.ui.theme.EcgTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = hiltViewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            EcgTheme(settings?.theme ?: com.rongon.ecgmonitor.data.settings.ThemeMode.SYSTEM) {
                Surface {
                    EcgAppRoot()
                    if (settings != null && settings?.disclaimerAccepted == false) {
                        DisclaimerDialog(onAccept = vm::acceptDisclaimer)
                    }
                }
            }
        }
    }
}

/** Holds app-wide settings for the activity (theme, first-launch disclaimer). */
@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: SettingsRepository,
) : ViewModel() {

    /** Null until loaded, so the disclaimer does not flash for returning users. */
    val settings: StateFlow<AppSettings?> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun acceptDisclaimer() {
        viewModelScope.launch { repository.update { it.copy(disclaimerAccepted = true) } }
    }
}
