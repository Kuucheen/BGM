package io.github.kuucheen.bettergithub.app.widgets

import androidx.compose.ui.graphics.toArgb
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.ColorMode
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.feature.widgets.WidgetPalette
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone

/** The palettes for the light and the dark mode of the system, which are the same if the user wants the app to ignore that mode. */
internal fun widgetPalettes(settings: AppSettings): Pair<WidgetPalette, WidgetPalette> {
    val light = theme(settings.lightTheme.value, PrimerThemeName.Light)
    val dark = theme(settings.darkTheme.value, PrimerThemeName.Dark)
    fun palette(name: PrimerThemeName) = name.colors(settings.increaseContrast.value).toWidgetPalette()
    return when (settings.colorMode.value) {
        ColorMode.System -> palette(light) to palette(dark)
        ColorMode.Light -> palette(light) to palette(light)
        ColorMode.Dark -> palette(dark) to palette(dark)
    }
}

private fun theme(name: String, default: PrimerThemeName) = PrimerThemeName.entries.firstOrNull { it.name == name } ?: default

fun PrimerColors.toWidgetPalette() = WidgetPalette(
    background = background.default.toArgb(),
    tile = background.muted.toArgb(),
    tones = WidgetTone.entries.associateWith { tone ->
        when (tone) {
            WidgetTone.Default -> foreground.default
            WidgetTone.Muted -> foreground.muted
            WidgetTone.Accent -> foreground.accent
            WidgetTone.Success -> foreground.success
            WidgetTone.Attention -> foreground.attention
            WidgetTone.Danger -> foreground.danger
            WidgetTone.Done -> foreground.done
        }.toArgb()
    },
    contributions = with(contribution) { listOf(level0, level1, level2, level3, level4) }.map { it.toArgb() },
)
