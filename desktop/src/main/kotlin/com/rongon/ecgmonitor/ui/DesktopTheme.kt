package com.rongon.ecgmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.rongon.ecgmonitor.data.settings.ThemeMode
import com.rongon.ecgmonitor.ui.theme.EcgTheme

/** Android's own font, so the text looks the same on Windows. */
private val Roboto = FontFamily(
    Font("font/Roboto-Regular.ttf", FontWeight.Normal),
    Font("font/Roboto-Medium.ttf", FontWeight.Medium),
    Font("font/Roboto-Bold.ttf", FontWeight.Bold),
)

private val RobotoTypography = Typography().run {
    fun TextStyle.roboto() = copy(fontFamily = Roboto)
    copy(
        displayLarge = displayLarge.roboto(),
        displayMedium = displayMedium.roboto(),
        displaySmall = displaySmall.roboto(),
        headlineLarge = headlineLarge.roboto(),
        headlineMedium = headlineMedium.roboto(),
        headlineSmall = headlineSmall.roboto(),
        titleLarge = titleLarge.roboto(),
        titleMedium = titleMedium.roboto(),
        titleSmall = titleSmall.roboto(),
        bodyLarge = bodyLarge.roboto(),
        bodyMedium = bodyMedium.roboto(),
        bodySmall = bodySmall.roboto(),
        labelLarge = labelLarge.roboto(),
        labelMedium = labelMedium.roboto(),
        labelSmall = labelSmall.roboto(),
    )
}

/** The Android theme (same colours) with the Roboto font. */
@Composable
fun DesktopTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    EcgTheme(mode) { MaterialTheme(typography = RobotoTypography, content = content) }
}
