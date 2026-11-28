package com.rongon.ecgmonitor.domain.model

/** Kinds of alerts the [com.rongon.ecgmonitor.domain.alert.AlertEngine] can raise. */
enum class AlertType { AF_SUSPECTED, FREQUENT_V_BEATS, LEAD_OFF_TOO_LONG, CONNECTION_LOST, SIGNAL_POOR_TOO_LONG }

/** Output of the alert engine. */
sealed interface AlertEvent {
    val type: AlertType
    val timestamp: Long

    /** A new alert that should be shown to the user. */
    data class Raised(override val type: AlertType, override val timestamp: Long) : AlertEvent

    /** The condition behind an earlier alert has ended. */
    data class Cleared(override val type: AlertType, override val timestamp: Long) : AlertEvent
}

/** User-configurable alert rules. Defaults follow the project specification. */
data class AlertSettings(
    val afEnabled: Boolean = true,
    val afConsecutiveWindows: Int = 3,
    val vBeatsEnabled: Boolean = true,
    val vBeatsThreshold: Int = 5,
    val vBeatsWindowCount: Int = 5,
    val leadOffEnabled: Boolean = true,
    val leadOffSeconds: Int = 10,
    val connectionLostEnabled: Boolean = true,
    val poorSignalEnabled: Boolean = true,
    val poorSignalSeconds: Int = 60,
    val cooldownMinutes: Int = 5,
    val vibrate: Boolean = true,
    val sound: Boolean = true,
)
