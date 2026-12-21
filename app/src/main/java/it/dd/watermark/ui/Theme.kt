package it.dd.watermark.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import it.dd.watermark.R
import it.dd.watermark.data.ThemeMode

/** Palette "Pista", la stessa del sito danieledeceglie.it: blu notte, rosso, Outfit. */
object Pista {
    val Navy = Color(0xFF0E1A2B)
    val Card = Color(0xFF16253A)
    val CardHigh = Color(0xFF1C2E48)
    val Deep = Color(0xFF0A1320)
    val Red = Color(0xFFE63B2E)
    val RedSoft = Color(0xFFFF7A6E)
    val Mute = Color(0xFFC5CFDC)
    val Live = Color(0xFF7BD88F)
}

val Outfit = FontFamily(
    Font(R.font.outfit_400, FontWeight.Normal),
    Font(R.font.outfit_500, FontWeight.Medium),
    Font(R.font.outfit_700, FontWeight.Bold),
    Font(R.font.outfit_800, FontWeight.ExtraBold),
    Font(R.font.outfit_900, FontWeight.Black),
)

private val Dark = darkColorScheme(
    primary = Pista.Red, onPrimary = Color.White,
    primaryContainer = Color(0xFF4A1F1C), onPrimaryContainer = Color(0xFFFFD9D5),
    secondary = Pista.RedSoft, onSecondary = Pista.Navy,
    secondaryContainer = Pista.CardHigh, onSecondaryContainer = Color.White,
    tertiary = Pista.Live, onTertiary = Pista.Navy,
    tertiaryContainer = Color(0xFF173A2A), onTertiaryContainer = Color(0xFFBDF2C9),
    background = Pista.Navy, onBackground = Color.White,
    surface = Pista.Navy, onSurface = Color.White,
    surfaceVariant = Pista.CardHigh, onSurfaceVariant = Pista.Mute,
    surfaceContainerLowest = Pista.Deep, surfaceContainerLow = Pista.Card,
    surfaceContainer = Pista.Card, surfaceContainerHigh = Pista.CardHigh, surfaceContainerHighest = Color(0xFF243A57),
    outline = Color(0xFF4A6080), outlineVariant = Color(0xFF263B57),
    error = Color(0xFFFF8A80), onError = Pista.Navy, errorContainer = Color(0xFF4A1F1C), onErrorContainer = Color(0xFFFFD9D5),
)

private val Light = lightColorScheme(
    primary = Pista.Red, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1DD), onPrimaryContainer = Color(0xFF5A0F09),
    secondary = Color(0xFFB3261E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4EE), onSecondaryContainer = Pista.Navy,
    tertiary = Color(0xFF1E7A3C), tertiaryContainer = Color(0xFFD8F3DF), onTertiaryContainer = Color(0xFF0B2E16),
    background = Color(0xFFF3F5F8), onBackground = Pista.Navy,
    surface = Color(0xFFF3F5F8), onSurface = Pista.Navy,
    surfaceVariant = Color(0xFFE6EBF2), onSurfaceVariant = Color(0xFF4A5A70),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEEF2F7), surfaceContainerHigh = Color(0xFFE6EBF2), surfaceContainerHighest = Color(0xFFDCE3EC),
    outline = Color(0xFF7A8AA0), outlineVariant = Color(0xFFD0D8E3),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFFE1DD), onErrorContainer = Color(0xFF5A0F09),
)

private fun typography(): Typography {
    val b = Typography()
    fun TextStyle.o(w: FontWeight? = null) = copy(fontFamily = Outfit, fontWeight = w ?: fontWeight)
    return Typography(
        displayLarge = b.displayLarge.o(FontWeight.Black).copy(letterSpacing = (-0.02).em),
        displayMedium = b.displayMedium.o(FontWeight.Black).copy(letterSpacing = (-0.02).em),
        displaySmall = b.displaySmall.o(FontWeight.Black).copy(letterSpacing = (-0.01).em),
        headlineLarge = b.headlineLarge.o(FontWeight.Black),
        headlineMedium = b.headlineMedium.o(FontWeight.Black),
        headlineSmall = b.headlineSmall.o(FontWeight.ExtraBold),
        titleLarge = b.titleLarge.o(FontWeight.ExtraBold),
        titleMedium = b.titleMedium.o(FontWeight.Bold),
        titleSmall = b.titleSmall.o(FontWeight.Bold),
        bodyLarge = b.bodyLarge.o(), bodyMedium = b.bodyMedium.o(), bodySmall = b.bodySmall.o(),
        labelLarge = b.labelLarge.o(FontWeight.Bold), labelMedium = b.labelMedium.o(FontWeight.Bold),
        labelSmall = b.labelSmall.o(FontWeight.Bold).copy(letterSpacing = 0.12.em),
    )
}

@Composable
fun DDTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = typography(), content = content)
}
