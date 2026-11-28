package org.jisr.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JisrColors = lightColorScheme(
    primary = Color(0xFF2F4B7C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE6F5),
    onPrimaryContainer = Color(0xFF14233F),
    background = Color(0xFFFAF8F3),
    onBackground = Color(0xFF1C1B1A),
    surface = Color(0xFFFAF8F3),
    onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFEFEBE0),
    onSurfaceVariant = Color(0xFF5A564D),
)

@Composable
fun JisrTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = JisrColors, content = content)
}
