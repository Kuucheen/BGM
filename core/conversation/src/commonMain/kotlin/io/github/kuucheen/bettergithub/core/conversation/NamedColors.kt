package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** The type of an issue in the color its organization chose. */
@Composable
fun IssueTypeLabel(
    type: IssueTypeUi,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) = NamedColorLabel(type.name, type.color.name, modifier, onClick)

/** The status of a card on a project, in the color of its column. */
@Composable
fun ProjectStatusLabel(status: ProjectStatusUi, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) =
    NamedColorLabel(status.name, status.color.name, modifier, onClick)

@Composable
private fun NamedColorLabel(text: String, colorName: String, modifier: Modifier, onClick: (() -> Unit)?) {
    val (foreground, background, border) = namedColors(colorName)
    Text(
        text = text,
        style = PrimerTheme.typography.caption.copy(fontWeight = FontWeight.Medium),
        color = foreground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(CircleShape).background(background).border(1.dp, border, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Foreground, background and border for the color names GitHub uses for issue types and project fields. */
@Composable
private fun namedColors(name: String): Triple<Color, Color, Color> {
    val foreground = PrimerTheme.colors.foreground
    val background = PrimerTheme.colors.background
    val border = PrimerTheme.colors.border
    return when (name) {
        "BLUE" -> Triple(foreground.accent, background.accentMuted, border.accentMuted)
        "GREEN" -> Triple(foreground.success, background.successMuted, border.successMuted)
        "YELLOW" -> Triple(foreground.attention, background.attentionMuted, border.attentionMuted)
        "ORANGE" -> Triple(foreground.severe, background.severeMuted, border.severeMuted)
        "RED" -> Triple(foreground.danger, background.dangerMuted, border.dangerMuted)
        "PINK" -> Triple(foreground.sponsors, background.sponsorsMuted, border.sponsorsMuted)
        "PURPLE" -> Triple(foreground.done, background.doneMuted, border.doneMuted)
        else -> Triple(foreground.muted, background.neutralMuted, border.default)
    }
}
