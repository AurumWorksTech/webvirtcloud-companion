package com.aurumworks.webvirtcloud

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val WvcColors = darkColorScheme(
    primary = Color(0xFF7AA2F7),
    onPrimary = Color(0xFF0B0F1A),
    secondary = Color(0xFF9ECE6A),
    onSecondary = Color(0xFF0B0F1A),
    background = Color(0xFF0F1117),
    onBackground = Color(0xFFE6E9F2),
    surface = Color(0xFF161A25),
    onSurface = Color(0xFFE6E9F2),
    surfaceVariant = Color(0xFF1E2433),
    onSurfaceVariant = Color(0xFFA9B1C7),
    error = Color(0xFFF7768E),
    onError = Color(0xFF1A0B0F),
    outline = Color(0xFF333B4F),
)

@Composable
fun WvcTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = WvcColors, content = content)
}
