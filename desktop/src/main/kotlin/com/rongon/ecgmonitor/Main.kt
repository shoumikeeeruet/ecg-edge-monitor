package com.rongon.ecgmonitor

import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import com.rongon.ecgmonitor.data.settings.ThemeMode
import com.rongon.ecgmonitor.di.AppGraph
import com.rongon.ecgmonitor.service.MonitoringService
import com.rongon.ecgmonitor.service.Popup
import com.rongon.ecgmonitor.ui.AlertPopupWindow
import com.rongon.ecgmonitor.ui.DesktopTheme
import com.rongon.ecgmonitor.ui.DisclaimerDialog
import com.rongon.ecgmonitor.ui.EcgAppRoot
import com.rongon.ecgmonitor.util.DesktopContext
import com.rongon.ecgmonitor.util.SingleInstance
import com.rongon.ecgmonitor.util.Strings
import com.rongon.ecgmonitor.util.appDataDir
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import javax.imageio.ImageIO

private const val PHONE_WIDTH_DP = 460
private const val PHONE_HEIGHT_DP = 900

fun main() {
    val dataDir = appDataDir()
    val instance = SingleInstance(dataDir)
    if (!instance.acquire()) return // already running: that window comes to the front

    val graph = AppGraph(dataDir)
    AppGraph.current = graph
    graph.scope.launch { graph.cleanUp() }
    // Closes the session properly when Windows shuts down or signs out.
    Runtime.getRuntime().addShutdownHook(
        Thread { runBlocking { withTimeoutOrNull(3_000) { MonitoringService.stopNow() } } },
    )

    // Phone-shaped window that also fits on small laptop screens.
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val windowSize = DpSize(PHONE_WIDTH_DP.dp, PHONE_HEIGHT_DP.coerceAtMost(screen.height).dp)

    application {
        val uiScope = rememberCoroutineScope()
        val icon = remember {
            val stream = checkNotNull(AppGraph::class.java.getResourceAsStream("/app_icon.png"))
            BitmapPainter(stream.use(ImageIO::read).toComposeImageBitmap())
        }
        val settings by graph.settings.settings.collectAsState(null)
        val monitoring by graph.monitor.isMonitoring.collectAsState()
        val status by remember { MonitoringService.status(graph) }.collectAsState(null)
        val popups by graph.notifier.popups.collectAsState()
        val theme = settings?.theme ?: ThemeMode.SYSTEM

        var windowVisible by remember { mutableStateOf(true) }
        var toFront by remember { mutableIntStateOf(0) } // changes when the window should come to the front

        fun showWindow() {
            windowVisible = true
            toFront++
        }

        fun exit() {
            uiScope.launch {
                MonitoringService.stopNow()
                exitApplication()
            }
        }

        LaunchedEffect(Unit) { instance.showRequests.collect { showWindow() } }

        if (isTraySupported) {
            Tray(
                icon = icon,
                tooltip = listOfNotNull(Strings.get(R.string.app_name), status).joinToString("\n"),
                onAction = ::showWindow,
                menu = {
                    Item("Open", onClick = ::showWindow)
                    Item("Stop monitoring", enabled = monitoring, onClick = { MonitoringService.stop(DesktopContext) })
                    Separator()
                    Item("Exit", onClick = ::exit)
                },
            )
        }

        Window(
            onCloseRequest = {
                if (monitoring && isTraySupported) {
                    // Like on the phone: closing the app does not stop monitoring.
                    windowVisible = false
                    graph.notifier.show(
                        Popup(
                            type = null,
                            title = "Monitoring is still on",
                            message = "The app is in the system tray, near the clock. Right-click its icon and choose Exit to close it.",
                        ),
                    )
                } else {
                    exit()
                }
            },
            state = rememberWindowState(position = WindowPosition(Alignment.Center), size = windowSize),
            visible = windowVisible,
            title = Strings.get(R.string.app_name),
            icon = icon,
        ) {
            LaunchedEffect(Unit) { window.minimumSize = Dimension(380, 520) }
            LaunchedEffect(toFront) {
                if (toFront > 0) {
                    window.isMinimized = false
                    window.toFront()
                    window.requestFocus()
                }
            }
            DesktopTheme(theme) {
                Surface {
                    EcgAppRoot()
                    // Null until loaded, so the disclaimer does not flash for returning users.
                    if (settings?.disclaimerAccepted == false) {
                        DisclaimerDialog(
                            onAccept = { uiScope.launch { graph.settings.update { it.copy(disclaimerAccepted = true) } } },
                        )
                    }
                }
            }
        }

        popups.lastOrNull()?.let { popup ->
            AlertPopupWindow(
                popup = popup,
                icon = icon,
                onOpenApp = ::showWindow,
                onDismiss = { graph.notifier.dismiss(popup) },
                theme = { content -> DesktopTheme(theme, content) },
            )
        }
    }
}
