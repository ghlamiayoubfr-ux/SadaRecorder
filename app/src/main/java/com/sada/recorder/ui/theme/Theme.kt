package com.sada.recorder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

object SadaColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0D1117)
    val SurfaceElevated = Color(0xFF151B24)
    val Border = Color(0xFF232C3B)
    val TextPrimary = Color(0xFFF3F6FA)
    val TextSecondary = Color(0xFF93A1B5)
    val AccentRed = Color(0xFFFF3B5C)
    val AccentRedSoft = Color(0x26FF3B5C)
    val ReadyGreen = Color(0xFF22C55E)
    val ReadyGreenSoft = Color(0x2422C55E)
    val BookmarkBlue = Color(0xFF38BDF8)
    val BookmarkBlueSoft = Color(0x2438BDF8)
    val WarningAmber = Color(0xFFF59E0B)
    val WarningAmberSoft = Color(0x24F59E0B)
}

private val SadaDarkScheme = darkColorScheme(
    primary = SadaColors.AccentRed,
    onPrimary = Color.White,
    secondary = SadaColors.BookmarkBlue,
    onSecondary = Color.Black,
    background = SadaColors.Background,
    onBackground = SadaColors.TextPrimary,
    surface = SadaColors.Surface,
    onSurface = SadaColors.TextPrimary,
    surfaceVariant = SadaColors.SurfaceElevated,
    onSurfaceVariant = SadaColors.TextSecondary,
    outline = SadaColors.Border
)

@Composable
fun SadaTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = SadaDarkScheme,
            content = content
        )
    }
}
