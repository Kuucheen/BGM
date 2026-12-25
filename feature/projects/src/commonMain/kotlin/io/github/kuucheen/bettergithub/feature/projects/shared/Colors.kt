package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectStatus

@Immutable
internal class OptionColors(val foreground: Color, val background: Color, val border: Color)

/** How github.com draws options of this color. */
@Composable
internal fun OptionColor.colors(): OptionColors {
    val foreground = PrimerTheme.colors.foreground
    val background = PrimerTheme.colors.background
    val border = PrimerTheme.colors.border
    return when (this) {
        OptionColor.BLUE -> OptionColors(foreground.accent, background.accentMuted, border.accentEmphasis)
        OptionColor.GREEN -> OptionColors(foreground.success, background.successMuted, border.successEmphasis)
        OptionColor.YELLOW -> OptionColors(foreground.attention, background.attentionMuted, border.attentionEmphasis)
        OptionColor.ORANGE -> OptionColors(foreground.severe, background.severeMuted, border.severeEmphasis)
        OptionColor.RED -> OptionColors(foreground.danger, background.dangerMuted, border.dangerEmphasis)
        OptionColor.PINK -> OptionColors(foreground.sponsors, background.sponsorsMuted, border.sponsorsEmphasis)
        OptionColor.PURPLE -> OptionColors(foreground.done, background.doneMuted, border.doneEmphasis)
        else -> OptionColors(foreground.muted, background.neutralMuted, border.neutralEmphasis)
    }
}

/** The ring github.com puts in front of board columns and groups. */
@Composable
internal fun OptionDot(color: OptionColor, modifier: Modifier = Modifier, size: Dp = 14.dp) {
    val colors = color.colors()
    Box(modifier.size(size).background(colors.background, CircleShape).border(2.dp, colors.border, CircleShape))
}

internal val projectStatuses = listOf(
    ProjectStatus.INACTIVE, ProjectStatus.ON_TRACK, ProjectStatus.AT_RISK, ProjectStatus.OFF_TRACK, ProjectStatus.COMPLETE,
)

internal val ProjectStatus.title: String get() = rawValue.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

internal val ProjectStatus.icon: ImageVector
    get() = when (this) {
        ProjectStatus.ON_TRACK -> Octicons.CheckCircle16
        ProjectStatus.AT_RISK -> Octicons.Alert16
        ProjectStatus.OFF_TRACK -> Octicons.XCircle16
        ProjectStatus.COMPLETE -> Octicons.CheckCircleFill16
        else -> Octicons.Circle16
    }

@Composable
internal fun ProjectStatusLabel(status: ProjectStatus, modifier: Modifier = Modifier) {
    val background = PrimerTheme.colors.background
    val color = when (status) {
        ProjectStatus.ON_TRACK -> background.successEmphasis
        ProjectStatus.AT_RISK -> background.attentionEmphasis
        ProjectStatus.OFF_TRACK -> background.dangerEmphasis
        ProjectStatus.COMPLETE -> background.doneEmphasis
        else -> background.neutralEmphasis
    }
    StateLabel(status.title, status.icon, color, modifier)
}
