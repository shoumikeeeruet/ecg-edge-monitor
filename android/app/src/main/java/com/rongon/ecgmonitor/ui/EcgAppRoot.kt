package com.rongon.ecgmonitor.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.ui.about.AboutScreen
import com.rongon.ecgmonitor.ui.about.DisclaimerCard
import com.rongon.ecgmonitor.ui.device.DeviceScreen
import com.rongon.ecgmonitor.ui.history.HistoryScreen
import com.rongon.ecgmonitor.ui.history.SessionDetailScreen
import com.rongon.ecgmonitor.ui.live.LiveScreen
import com.rongon.ecgmonitor.ui.navigation.AboutRoute
import com.rongon.ecgmonitor.ui.navigation.DeviceRoute
import com.rongon.ecgmonitor.ui.navigation.HistoryRoute
import com.rongon.ecgmonitor.ui.navigation.LiveRoute
import com.rongon.ecgmonitor.ui.navigation.SessionDetailRoute
import com.rongon.ecgmonitor.ui.navigation.SettingsRoute
import com.rongon.ecgmonitor.ui.settings.SettingsScreen

private data class TopLevel<T : Any>(val route: T, @StringRes val label: Int, val icon: ImageVector)

private val topLevel = listOf(
    TopLevel(LiveRoute, R.string.nav_live, Icons.Filled.MonitorHeart),
    TopLevel(HistoryRoute, R.string.nav_history, Icons.Filled.History),
    TopLevel(DeviceRoute, R.string.nav_device, Icons.Filled.Bluetooth),
    TopLevel(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings),
)

/** App shell: top bar, bottom navigation and the navigation graph. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EcgAppRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val destination: NavDestination? = backStack?.destination
    val isTopLevel = topLevel.any { t -> destination?.hasRoute(t.route::class) == true }
    val title = when {
        destination?.hasRoute(SessionDetailRoute::class) == true -> stringResource(R.string.session_detail_title)
        destination?.hasRoute(AboutRoute::class) == true -> stringResource(R.string.about_title)
        else -> topLevel.firstOrNull { destination?.hasRoute(it.route::class) == true }?.let { stringResource(it.label) }
            ?: stringResource(R.string.app_name)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (!isTopLevel && destination != null) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                topLevel.forEach { item ->
                    val selected = destination?.hierarchy?.any { it.hasRoute(item.route::class) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            nav.navigate(item.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(stringResource(item.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = LiveRoute, modifier = Modifier.padding(padding)) {
            composable<LiveRoute> {
                LiveScreen(onOpenDevice = {
                    nav.navigate(DeviceRoute) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                })
            }
            composable<HistoryRoute> { HistoryScreen(onOpenSession = { nav.navigate(SessionDetailRoute(it)) }) }
            composable<SessionDetailRoute> { SessionDetailScreen(onDeleted = { nav.popBackStack() }) }
            composable<DeviceRoute> { DeviceScreen() }
            composable<SettingsRoute> { SettingsScreen(onOpenAbout = { nav.navigate(AboutRoute) }) }
            composable<AboutRoute> { AboutScreen() }
        }
    }
}

/** Shown on first launch until the user accepts it. */
@Composable
fun DisclaimerDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.welcome_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DisclaimerCard()
                Text(stringResource(R.string.welcome_text))
            }
        },
        confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(R.string.action_understand)) } },
    )
}
