package com.callassistant.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * One Dialer / ColorOS 17 "Frosted Night Glass" color scheme over OLED pitch black (#000000).
 */
private val FrostedNightDarkColorScheme = darkColorScheme(
    primary = Color(0xFF24B232),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0x3324B232),
    onPrimaryContainer = Color(0xFFE6FFFFFF),
    secondary = Color(0xFF404040),
    onSecondary = Color(0xE6FFFFFF),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xB8FFFFFF),
    background = Color(0xFF000000),
    onBackground = Color(0xE6FFFFFF),
    surface = Color(0xFF1A1A1A),
    onSurface = Color(0xE6FFFFFF),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0x8AFFFFFF),
    outline = Color(0x33FFFFFF),
    error = Color(0xFFEB3B2F),
    onError = Color(0xFFFFFFFF)
)

@Composable
fun CallAssistantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FrostedNightDarkColorScheme,
        content = content
    )
}
