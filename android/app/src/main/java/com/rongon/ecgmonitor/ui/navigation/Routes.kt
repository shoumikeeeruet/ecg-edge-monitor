package com.rongon.ecgmonitor.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe navigation routes. */
@Serializable object LiveRoute

@Serializable object HistoryRoute

@Serializable object DeviceRoute

@Serializable object SettingsRoute

@Serializable object AboutRoute

@Serializable data class SessionDetailRoute(val sessionId: Long)
