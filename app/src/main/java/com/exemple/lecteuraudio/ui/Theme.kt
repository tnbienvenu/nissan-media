package com.exemple.lecteuraudio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.exemple.lecteuraudio.R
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

/** Police Inter embarquée : tracé net et régulier à toutes les tailles, identique sur tous les appareils. */
val InterFont = FontFamily(
    Font(R.font.inter_light, FontWeight.Light),
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold),
)

/** Applique la police à tous les styles du thème, sans marge de police parasite. */
private fun Typography.withInter(): Typography {
    fun TextStyle.f() = copy(
        fontFamily = InterFont,
        platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
    )
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

private val base = Typography().withInter()

/** Libellés en capitales très espacées, à la manière des instruments de bord. */
private val typography = base.copy(
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Light, letterSpacing = 1.sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Light, letterSpacing = 0.5.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 2.sp),
    labelMedium = base.labelMedium.copy(letterSpacing = 2.sp),
    labelSmall = base.labelSmall.copy(letterSpacing = 1.5.sp),
)

/** Style des petits titres de section (« BIBLIOTHÈQUE », « ÉGALISEUR »...). */
val SectionTitle = TextStyle(fontFamily = InterFont, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 4.sp)

/** Flat design, jour : aplats bleu très clair, texte bleu nuit (pack autoradio). */
private val flatDay = lightColorScheme(
    primary = FlatColors.DayAccent,
    onPrimary = Color.White,
    primaryContainer = FlatColors.DaySelected,
    onPrimaryContainer = Color(0xFF0E3A73),
    secondary = Color(0xFF4A5566),
    onSecondary = Color.White,
    secondaryContainer = FlatColors.DaySelected,
    onSecondaryContainer = FlatColors.DayText,
    tertiary = FlatColors.DayAccent,
    background = FlatColors.DayBackground,
    onBackground = FlatColors.DayText,
    surface = FlatColors.DayPanel,
    onSurface = FlatColors.DayText,
    surfaceVariant = Color(0xFFE3ECF7),
    onSurfaceVariant = FlatColors.DayTextSoft,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = FlatColors.DayPanel,
    surfaceContainer = FlatColors.DayPanel,
    surfaceContainerHigh = Color(0xFFE8F0FA),
    surfaceContainerHighest = Color(0xFFE0EAF6),
    outline = FlatColors.DayBorder,
    outlineVariant = Color(0xFFD9E4F1),
)

/** Flat design, nuit : bleu nuit, texte clair, accent bleu doux (pas de halos). */
private val flatNight = darkColorScheme(
    primary = FlatColors.NightAccent,
    onPrimary = FlatColors.NightBackground,
    primaryContainer = FlatColors.NightSelected,
    onPrimaryContainer = FlatColors.NightText,
    secondary = FlatColors.NightTextSoft,
    onSecondary = FlatColors.NightBackground,
    secondaryContainer = FlatColors.NightSelected,
    onSecondaryContainer = FlatColors.NightText,
    tertiary = FlatColors.NightAccent,
    background = FlatColors.NightBackground,
    onBackground = FlatColors.NightText,
    surface = FlatColors.NightPanel,
    onSurface = FlatColors.NightText,
    surfaceVariant = Color(0xFF1E3250),
    onSurfaceVariant = FlatColors.NightTextSoft,
    surfaceContainerLowest = Color(0xFF08101D),
    surfaceContainerLow = FlatColors.NightPanel,
    surfaceContainer = FlatColors.NightPanel,
    surfaceContainerHigh = Color(0xFF1E3250),
    surfaceContainerHighest = Color(0xFF243B5C),
    outline = FlatColors.NightBorder,
    outlineVariant = Color(0xFF22344F),
)

/** Typographie plus sobre pour le Flat design (pas de capitales très espacées). */
private val flatTypography = base.copy(
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium),
)

@Composable
fun LecteurTheme(content: @Composable () -> Unit) {
    val skin = rememberSkin()
    val scheme = when {
        !skin.flat -> colors
        skin.night -> flatNight
        else -> flatDay
    }
    // Icônes de la barre d'état foncées sur le thème clair
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
            androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = skin.flatDay
        }
    }
    CompositionLocalProvider(LocalSkin provides skin) {
        MaterialTheme(colorScheme = scheme, typography = if (skin.flat) flatTypography else typography, content = content)
    }
}
