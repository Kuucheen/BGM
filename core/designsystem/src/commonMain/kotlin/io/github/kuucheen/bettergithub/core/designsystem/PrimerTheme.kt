package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerThemes
import io.github.kuucheen.bettergithub.core.designsystem.resources.Res
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_bold
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_italic
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_medium
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_mono_regular
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_mono_semibold
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_regular
import io.github.kuucheen.bettergithub.core.designsystem.resources.mona_sans_semibold
import org.jetbrains.compose.resources.Font

/** The themes from github.com/settings/appearance. */
enum class PrimerThemeName(val title: String, val isDark: Boolean) {
    Light("Light default", false),
    LightHighContrast("Light high contrast", false),
    LightColorblind("Light Protanopia & Deuteranopia", false),
    LightTritanopia("Light Tritanopia", false),
    Dark("Dark default", true),
    DarkHighContrast("Dark high contrast", true),
    DarkDimmed("Dark dimmed", true),
    DarkColorblind("Dark Protanopia & Deuteranopia", true),
    DarkTritanopia("Dark Tritanopia", true),
    ;

    /** The token set of this theme, or its high contrast version. */
    fun colors(increaseContrast: Boolean = false): PrimerColors = when (this) {
        Light -> if (increaseContrast) PrimerThemes.LightHighContrast else PrimerThemes.Light
        LightHighContrast -> PrimerThemes.LightHighContrast
        LightColorblind -> if (increaseContrast) PrimerThemes.LightColorblindHighContrast else PrimerThemes.LightColorblind
        LightTritanopia -> if (increaseContrast) PrimerThemes.LightTritanopiaHighContrast else PrimerThemes.LightTritanopia
        Dark -> if (increaseContrast) PrimerThemes.DarkHighContrast else PrimerThemes.Dark
        DarkHighContrast -> PrimerThemes.DarkHighContrast
        DarkDimmed -> if (increaseContrast) PrimerThemes.DarkDimmedHighContrast else PrimerThemes.DarkDimmed
        DarkColorblind -> if (increaseContrast) PrimerThemes.DarkColorblindHighContrast else PrimerThemes.DarkColorblind
        DarkTritanopia -> if (increaseContrast) PrimerThemes.DarkTritanopiaHighContrast else PrimerThemes.DarkTritanopia
    }
}

/** Code has to be shown as it is written: `!=` and `--flag`, not `≠` and `–flag`. */
private const val NO_LIGATURES = "calt 0, liga 0"

/** Primer's type scale, slightly enlarged for reading at arm's length. */
@Immutable
class PrimerTypography(sans: FontFamily, val mono: FontFamily) {
    /** Screen headings such as an issue title. */
    val titleLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 30.sp)

    /** Section headings. */
    val titleMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp)

    /** Top bars, card headings and the first line of list rows. */
    val titleSmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)

    /** Long text: comments and descriptions. */
    val bodyLarge = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)

    /** The default for everything else. */
    val bodyMedium = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp)

    /** Metadata below titles. */
    val bodySmall = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp)

    /** Labels, counters and timestamps. */
    val caption = TextStyle(fontFamily = sans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)

    val button = TextStyle(fontFamily = sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)

    val codeBlock = TextStyle(
        fontFamily = mono, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 1.55.em, fontFeatureSettings = NO_LIGATURES,
    )

    /** Commit hashes and branch names in running text. */
    val codeInline = TextStyle(
        fontFamily = mono, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 18.sp, fontFeatureSettings = NO_LIGATURES,
    )
}

val LocalPrimerColors = staticCompositionLocalOf { PrimerThemes.Light }
val LocalPrimerTypography = staticCompositionLocalOf { PrimerTypography(FontFamily.SansSerif, FontFamily.Monospace) }

object PrimerTheme {
    val colors: PrimerColors
        @Composable @ReadOnlyComposable get() = LocalPrimerColors.current

    val typography: PrimerTypography
        @Composable @ReadOnlyComposable get() = LocalPrimerTypography.current
}

@Composable
private fun rememberPrimerTypography(): PrimerTypography {
    val sans = FontFamily(
        Font(Res.font.mona_sans_regular, FontWeight.Normal),
        Font(Res.font.mona_sans_italic, FontWeight.Normal, FontStyle.Italic),
        Font(Res.font.mona_sans_medium, FontWeight.Medium),
        Font(Res.font.mona_sans_semibold, FontWeight.SemiBold),
        Font(Res.font.mona_sans_bold, FontWeight.Bold),
    )
    val mono = FontFamily(
        Font(Res.font.mona_sans_mono_regular, FontWeight.Normal),
        Font(Res.font.mona_sans_mono_semibold, FontWeight.SemiBold),
    )
    return remember(sans, mono) { PrimerTypography(sans, mono) }
}

/** Applies Primer to its content, including the Material components the app is built on. */
@Composable
fun PrimerTheme(
    colors: PrimerColors = (if (isSystemInDarkTheme()) PrimerThemeName.Dark else PrimerThemeName.Light).colors(),
    content: @Composable () -> Unit,
) {
    val typography = rememberPrimerTypography()
    MaterialTheme(colorScheme = remember(colors) { colors.toMaterial() }, typography = remember(typography) { typography.toMaterial() }) {
        CompositionLocalProvider(
            LocalPrimerColors provides colors,
            LocalPrimerTypography provides typography,
            LocalContentColor provides colors.foreground.default,
            LocalTextStyle provides typography.bodyMedium,
            LocalTextSelectionColors provides TextSelectionColors(colors.foreground.accent, colors.component.selection),
            content = content,
        )
    }
}

private fun PrimerColors.toMaterial() = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
    primary = background.accentEmphasis,
    onPrimary = foreground.onEmphasis,
    primaryContainer = background.accentMuted,
    onPrimaryContainer = foreground.default,
    secondary = foreground.muted,
    secondaryContainer = control.transparentSelected,
    onSecondaryContainer = foreground.default,
    background = background.default,
    onBackground = foreground.default,
    surface = background.default,
    onSurface = foreground.default,
    surfaceVariant = background.muted,
    onSurfaceVariant = foreground.muted,
    surfaceTint = background.default,
    surfaceContainerLowest = background.default,
    surfaceContainerLow = component.overlayBg,
    surfaceContainer = component.overlayBg,
    surfaceContainerHigh = component.overlayBg,
    surfaceContainerHighest = background.muted,
    inverseSurface = background.emphasis,
    inverseOnSurface = foreground.onEmphasis,
    error = foreground.danger,
    onError = foreground.onEmphasis,
    outline = border.default,
    outlineVariant = border.muted,
    scrim = component.overlayBackdrop,
)

private fun PrimerTypography.toMaterial() = Typography(
    headlineLarge = titleLarge, headlineMedium = titleLarge, headlineSmall = titleMedium,
    titleLarge = titleMedium, titleMedium = titleSmall, titleSmall = titleSmall,
    bodyLarge = bodyLarge, bodyMedium = bodyMedium, bodySmall = bodySmall,
    labelLarge = button, labelMedium = caption, labelSmall = caption,
)
