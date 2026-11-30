package com.exemple.lecteuraudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette « tableau de bord » : noir profond, bleu électrique, argent. */
object Palette {
    val Fond = Color(0xFF05070A)
    val Panneau = Color(0xFF0D1117)
    val PanneauClair = Color(0xFF161C25)
    val Bleu = Color(0xFF2F8CFF)
    val BleuSombre = Color(0xFF0B3A73)
    val Argent = Color(0xFFC9CED6)
    val Gris = Color(0xFF7D8696)
    val Blanc = Color(0xFFF2F4F7)
}

private val colors = darkColorScheme(
    primary = Palette.Bleu,
    onPrimary = Color.White,
    primaryContainer = Palette.BleuSombre,
    onPrimaryContainer = Palette.Blanc,
    secondary = Palette.Argent,
    onSecondary = Palette.Fond,
    secondaryContainer = Palette.PanneauClair,
    onSecondaryContainer = Palette.Blanc,
    tertiary = Palette.Argent,
    surfaceContainerHighest = Palette.PanneauClair,
    surfaceContainerLow = Palette.Panneau,
    background = Palette.Fond,
    onBackground = Palette.Blanc,
    surface = Palette.Fond,
    onSurface = Palette.Blanc,
    surfaceVariant = Palette.PanneauClair,
    onSurfaceVariant = Palette.Gris,
    surfaceContainer = Palette.Panneau,
    surfaceContainerHigh = Palette.PanneauClair,
    outline = Color(0xFF2A3340),
)

private val base = Typography()

/** Libellés en capitales très espacées, à la manière des instruments de bord. */
private val typography = base.copy(
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Light, letterSpacing = 1.sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Light, letterSpacing = 0.5.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 2.sp),
    labelMedium = base.labelMedium.copy(letterSpacing = 2.sp),
    labelSmall = base.labelSmall.copy(letterSpacing = 1.5.sp),
)

/** Style des petits titres de section (« BIBLIOTHÈQUE », « ÉGALISEUR »...). */
val SectionTitle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp)

@Composable
fun LecteurTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
