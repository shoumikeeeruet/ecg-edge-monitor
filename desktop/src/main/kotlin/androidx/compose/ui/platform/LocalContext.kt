package androidx.compose.ui.platform

import androidx.compose.runtime.staticCompositionLocalOf
import com.rongon.ecgmonitor.util.DesktopContext

/** Stand-in for Android's `LocalContext`. The shared screens only pass it on to `util` and `service`. */
val LocalContext = staticCompositionLocalOf { DesktopContext }
