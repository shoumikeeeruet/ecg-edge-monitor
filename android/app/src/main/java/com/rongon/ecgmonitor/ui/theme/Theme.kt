package com.rongon.ecgmonitor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.rongon.ecgmonitor.data.settings.ThemeMode

/** Fixed state colours. Always shown together with an icon and text (never colour alone). */
object StateColors {
    val good = Color(0xFF2E7D32)
    val usable = Color(0xFFF9A825)
    val bad = Color(0xFFC62828)
    val neutral = Color(0xFF757575)
    val normal = Color(0xFF00897B)
    val af = Color(0xFFD84315)
    val other = Color(0xFF3949AB)
    val beatN = Color(0xFF00897B)
    val beatS = Color(0xFFF9A825)
    val beatV = Color(0xFFC62828)
}

private val Light = lightColorScheme(
    primary = Color(0xFFB71C1C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDAD5),
    onPrimaryContainer = Color(0xFF410001),
    secondary = Color(0xFF00897B),
    tertiary = Color(0xFF3949AB),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4A9),
    onPrimary = Color(0xFF690002),
    primaryContainer = Color(0xFF930006),
    onPrimaryContainer = Color(0xFFFFDAD5),
    secondary = Color(0xFF4DB6AC),
    tertiary = Color(0xFF9FA8DA),
)

@Composable
fun EcgTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
