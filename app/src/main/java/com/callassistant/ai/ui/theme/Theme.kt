package com.callassistant.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LiquidDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF271702),
    primaryContainer = Color(0x33F59E0B),
    onPrimaryContainer = Color(0xFFFEF3C7),
    secondary = Color(0xFFFB7185),
    onSecondary = Color(0xFF3A0714),
    secondaryContainer = Color(0x33FB7185),
    onSecondaryContainer = Color(0xFFFFE4E6),
    background = Color(0xFF0A080D),
    onBackground = Color(0xFFFAF8F5),
    surface = Color(0x1FFFFFFF),
    onSurface = Color(0xFFFAF8F5),
    surfaceVariant = Color(0x18FFFFFF),
    onSurfaceVariant = Color(0xB8E7E5E4),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A)
)

@Composable
fun CallAssistantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LiquidDarkColorScheme,
        content = content
    )
}
