package com.asa.alarm.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class Accent(val light: Color, val dark: Color, val label: String, val labelJa: String) {
    BLUE(Color(0xFF3568A8), Color(0xFF9CBFF0), "Blue", "青"),
    TEAL(Color(0xFF0F766E), Color(0xFF5EEAD4), "Teal", "緑"),
    PLUM(Color(0xFF7E3A8A), Color(0xFFD8B4FE), "Plum", "紫"),
    SLATE(Color(0xFF475569), Color(0xFFCBD5E1), "Slate", "灰")
}

private fun light(accent: Accent) = lightColorScheme(
    primary = accent.light,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD8E7FA),
    onPrimaryContainer = Color(0xFF0A2547),
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF1B1D22),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B1D22),
    surfaceVariant = Color(0xFFEEF0F4),
    onSurfaceVariant = Color(0xFF5A6068),
    secondary = Color(0xFF3E7A5E)
)

private fun dark(accent: Accent) = darkColorScheme(
    primary = accent.dark,
    onPrimary = Color(0xFF0A2547),
    background = Color(0xFF121417),
    onBackground = Color(0xFFE7E9EC),
    surface = Color(0xFF1A1D21),
    onSurface = Color(0xFFE7E9EC),
    surfaceVariant = Color(0xFF25282D),
    onSurfaceVariant = Color(0xFFA6ACB4),
    secondary = Color(0xFF9DBF9B)
)

@Composable
fun AsaTheme(
    dark: Boolean = isSystemInDarkTheme(),
    accent: Accent = Accent.BLUE,
    content: @Composable () -> Unit
) {
    MaterialTheme(colorScheme = if (dark) dark(accent) else light(accent), content = content)
}
