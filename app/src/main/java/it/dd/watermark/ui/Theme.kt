package it.dd.watermark.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import it.dd.watermark.data.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF8A5A1F), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB6), onPrimaryContainer = Color(0xFF2C1700),
    secondary = Color(0xFF6F5B40), background = Color(0xFFFDF8F3), surface = Color(0xFFFDF8F3),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB95C), onPrimary = Color(0xFF482900),
    primaryContainer = Color(0xFF693C00), onPrimaryContainer = Color(0xFFFFDDB6),
    secondary = Color(0xFFDDC2A1), background = Color(0xFF151311), surface = Color(0xFF151311),
)

@Composable
fun DDTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
