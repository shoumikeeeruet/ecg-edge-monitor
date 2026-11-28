package com.rongon.ecgmonitor.domain.model

/** Connection state shared by every transport. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Scanning : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val deviceName: String, val isDemo: Boolean = false) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

/** Which transport the app uses to receive readings. */
enum class TransportType { BLE, DEMO }

/** Scripted demo scenarios, so every state can be shown without hardware. */
enum class DemoScenario { FULL_TOUR, NORMAL, AF_EPISODE, NOISY, LEAD_OFF }

/** What to connect to. */
sealed interface DeviceTarget {
    data class Ble(val address: String, val name: String) : DeviceTarget
    data class Demo(val scenario: DemoScenario) : DeviceTarget
}

/** A BLE device found while scanning. */
data class ScannedDevice(val address: String, val name: String, val rssi: Int)

/** Live link statistics shown on the Device screen. */
data class LinkStats(
    val frames: Long = 0,
    val parseErrors: Long = 0,
    val seqGaps: Long = 0,
    val mtu: Int? = null,
    val rssi: Int? = null,
    val firmwareVersion: Int? = null,
    val lastSeen: Long? = null,
)
