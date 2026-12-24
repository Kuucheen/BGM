package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors

/** A theme to choose, with a small drawing of an issue list in its colors. */
@Composable
internal fun ThemeOption(
    theme: PrimerThemeName,
    increaseContrast: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = remember(theme, increaseContrast) { theme.colors(increaseContrast) }
    val colors = PrimerTheme.colors
    Column(
        modifier.clip(PrimerShape).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        Arrangement.spacedBy(6.dp),
    ) {
        val border = if (selected) colors.border.accentEmphasis else colors.border.default
        ThemePreview(preview, Modifier.clip(PrimerShape).border(if (selected) 2.dp else 1.dp, border, PrimerShape))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
            RadioButton(selected, onClick = null)
            Text(
                theme.title,
                Modifier.weight(1f).padding(top = 4.dp),
                style = PrimerTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ThemePreview(colors: PrimerColors, modifier: Modifier) {
    Column(modifier.fillMaxWidth().background(colors.background.default)) {
        Row(
            Modifier.fillMaxWidth().background(colors.component.headerBg).padding(horizontal = 10.dp, vertical = 8.dp),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Box(Modifier.size(12.dp).background(colors.foreground.default, CircleShape))
            Line(40.dp, colors.foreground.default)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(28.dp, 12.dp).background(colors.button.primaryBg, RoundedCornerShape(3.dp)))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border.default))
        PreviewRow(colors, colors.foreground.open, 82.dp)
        PreviewRow(colors, colors.foreground.closed, 58.dp)
        PreviewRow(colors, colors.foreground.done, 70.dp)
    }
}

@Composable
private fun PreviewRow(colors: PrimerColors, state: Color, titleWidth: Dp) {
    Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).border(2.dp, state, CircleShape))
        Line(titleWidth, colors.foreground.default)
        Line(16.dp, colors.foreground.accent)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border.muted))
}

@Composable
private fun Line(width: Dp, color: Color) = Box(Modifier.width(width).height(4.dp).background(color.copy(alpha = color.alpha * 0.8f), CircleShape))
