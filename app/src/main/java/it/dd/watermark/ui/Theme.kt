package it.dd.watermark.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import it.dd.watermark.data.ThemeMode

// Palette del marchio DCD: antracite caldo + ambra (come l'icona). Non usa i colori dello sfondo di sistema.
private val Amber = Color(0xFFE0A458)

private val Light = lightColorScheme(
    primary = Color(0xFF8A5A1F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB6), onPrimaryContainer = Color(0xFF2C1700),
    secondary = Color(0xFF6F5B40), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E0C8), onSecondaryContainer = Color(0xFF261A0B),
    tertiary = Color(0xFF51643F), tertiaryContainer = Color(0xFFD3EABB), onTertiaryContainer = Color(0xFF102004),
    background = Color(0xFFFBF8F4), onBackground = Color(0xFF1F1B18),
    surface = Color(0xFFFBF8F4), onSurface = Color(0xFF1F1B18),
    surfaceVariant = Color(0xFFEFE6DC), onSurfaceVariant = Color(0xFF4F4539),
    surfaceContainerLow = Color(0xFFF6F1EB), surfaceContainer = Color(0xFFF1EBE4),
    surfaceContainerHigh = Color(0xFFEBE4DC), outline = Color(0xFF817567), outlineVariant = Color(0xFFD3C4B4),
)
private val Dark = darkColorScheme(
    primary = Amber, onPrimary = Color(0xFF482900),
    primaryContainer = Color(0xFF693C00), onPrimaryContainer = Color(0xFFFFDDB6),
    secondary = Color(0xFFDDC2A1), onSecondary = Color(0xFF3E2D16),
    secondaryContainer = Color(0xFF56432A), onSecondaryContainer = Color(0xFFFADEBC),
    tertiary = Color(0xFFB7CEA1), tertiaryContainer = Color(0xFF394C29), onTertiaryContainer = Color(0xFFD3EABB),
    background = Color(0xFF151311), onBackground = Color(0xFFEAE1D9),
    surface = Color(0xFF151311), onSurface = Color(0xFFEAE1D9),
    surfaceVariant = Color(0xFF4F4539), onSurfaceVariant = Color(0xFFD3C4B4),
    surfaceContainerLow = Color(0xFF1D1B18), surfaceContainer = Color(0xFF221F1C),
    surfaceContainerHigh = Color(0xFF2C2926), outline = Color(0xFF9C8F80), outlineVariant = Color(0xFF4F4539),
)

@Composable
fun DDTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
