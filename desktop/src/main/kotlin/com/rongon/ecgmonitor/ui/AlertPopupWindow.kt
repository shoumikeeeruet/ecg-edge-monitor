package com.rongon.ecgmonitor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.rongon.ecgmonitor.service.Popup
import com.rongon.ecgmonitor.ui.theme.StateColors
import kotlinx.coroutines.delay

private const val POPUP_MS = 15_000L

/** Small always-on-top message at the bottom right. It never takes the keyboard focus. */
@Composable
fun AlertPopupWindow(
    popup: Popup,
    icon: Painter,
    onOpenApp: () -> Unit,
    onDismiss: () -> Unit,
    theme: @Composable (@Composable () -> Unit) -> Unit,
) {
    LaunchedEffect(popup) {
        delay(POPUP_MS)
        onDismiss()
    }
    Window(
        onCloseRequest = onDismiss,
        state = rememberWindowState(
            position = WindowPosition(Alignment.BottomEnd),
            size = DpSize(400.dp, 136.dp),
        ),
        title = popup.title,
        icon = icon,
        undecorated = true,
        resizable = false,
        focusable = false,
        alwaysOnTop = true,
    ) {
        theme {
            Surface(
                Modifier.fillMaxSize().clickable {
                    onOpenApp()
                    onDismiss()
                },
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (popup.type != null) {
                        Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = StateColors.bad)
                    } else {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(popup.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(popup.message, style = MaterialTheme.typography.bodyMedium)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                }
            }
        }
    }
}
