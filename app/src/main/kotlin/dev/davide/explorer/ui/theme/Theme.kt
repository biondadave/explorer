package dev.davide.explorer.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Solid-Explorer-ish blue accent. */
val Accent = Color(0xFF4C8DFF)

private val DarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF06101F),
    primaryContainer = Color(0xFF1E3559),
    onPrimaryContainer = Color(0xFFD5E4FF),
    secondary = Color(0xFF8FB4F0),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE4E8EF),
    surface = Color(0xFF151A21),
    onSurface = Color(0xFFE4E8EF),
    surfaceVariant = Color(0xFF1D242E),
    onSurfaceVariant = Color(0xFF8F9AAA),
    surfaceContainer = Color(0xFF1A2029),
    surfaceContainerHigh = Color(0xFF222A35),
    outline = Color(0xFF3A4553),
    outlineVariant = Color(0xFF262F3A),
    error = Color(0xFFE5484D),
    onError = Color(0xFF1A0709),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1667D8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E6FF),
    onPrimaryContainer = Color(0xFF0A2C5C),
    secondary = Color(0xFF4A6280),
    background = Color(0xFFF4F6F9),
    onBackground = Color(0xFF161B22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF161B22),
    surfaceVariant = Color(0xFFEDF0F5),
    onSurfaceVariant = Color(0xFF5D6876),
    surfaceContainer = Color(0xFFF7F9FC),
    surfaceContainerHigh = Color(0xFFEDF1F6),
    outline = Color(0xFFB6BFCC),
    outlineVariant = Color(0xFFE0E5EC),
    error = Color(0xFFD32F2F),
    onError = Color.White,
)

@Composable
fun ExplorerTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}
