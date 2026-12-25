package com.rongon.ecgmonitor.service

import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.domain.model.AlertSettings
import com.rongon.ecgmonitor.domain.model.AlertType
import com.rongon.ecgmonitor.util.Strings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.awt.Toolkit

/** One message in the pop-up at the bottom right of the screen. [type] is null for app messages. */
data class Popup(val type: AlertType?, val title: String, val message: String)

/**
 * Raises alerts on Windows. The app draws its own small pop-up window instead of a Windows toast,
 * so the Sound switch works and "Do not disturb" cannot hide a health alert.
 */
class AlertNotifier {

    private val _popups = MutableStateFlow<List<Popup>>(emptyList())

    /** Messages on screen, oldest first. */
    val popups: StateFlow<List<Popup>> = _popups.asStateFlow()

    /** Short, careful text for each alert type. */
    fun messageFor(type: AlertType): String = Strings.get(
        when (type) {
            AlertType.AF_SUSPECTED -> R.string.alert_af
            AlertType.FREQUENT_V_BEATS -> R.string.alert_v_beats
            AlertType.LEAD_OFF_TOO_LONG -> R.string.alert_lead_off
            AlertType.CONNECTION_LOST -> R.string.alert_connection_lost
            AlertType.SIGNAL_POOR_TOO_LONG -> R.string.alert_poor_signal
        },
    )

    private fun titleFor(type: AlertType): String = Strings.get(
        when (type) {
            AlertType.AF_SUSPECTED -> R.string.alert_af_title
            AlertType.FREQUENT_V_BEATS -> R.string.alert_v_beats_title
            AlertType.LEAD_OFF_TOO_LONG -> R.string.alert_lead_off_title
            AlertType.CONNECTION_LOST -> R.string.alert_connection_lost_title
            AlertType.SIGNAL_POOR_TOO_LONG -> R.string.alert_poor_signal_title
        },
    )

    fun showAlert(type: AlertType, settings: AlertSettings) {
        show(Popup(type, titleFor(type), messageFor(type)))
        if (settings.sound) Toolkit.getDefaultToolkit().beep()
    }

    /** The condition behind an alert has ended. */
    fun cancelAlert(type: AlertType) = _popups.update { list -> list.filter { it.type != type } }

    fun show(popup: Popup) = _popups.update { list -> list.filter { it.type != popup.type } + popup }

    fun dismiss(popup: Popup) = _popups.update { it - popup }
}
