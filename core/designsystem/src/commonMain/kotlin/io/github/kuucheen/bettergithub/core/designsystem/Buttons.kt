package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors

enum class ButtonVariant { Default, Primary, Danger, Outline, Invisible }

enum class ButtonSize(internal val height: Dp, internal val padding: Dp) {
    Small(32.dp, 10.dp),
    Medium(38.dp, 14.dp),
    Large(46.dp, 18.dp),
}

private class ButtonColors(val bg: Color, val bgPressed: Color, val fg: Color, val fgPressed: Color, val border: Color, val bgDisabled: Color, val fgDisabled: Color)

private fun PrimerColors.button(variant: ButtonVariant): ButtonColors = with(button) {
    when (variant) {
        ButtonVariant.Default -> ButtonColors(defaultBg, defaultBgPressed, defaultFg, defaultFg, defaultBorder, defaultBgDisabled, defaultFgDisabled)
        ButtonVariant.Primary -> ButtonColors(primaryBg, primaryBgPressed, primaryFg, primaryFg, primaryBorder, primaryBgDisabled, primaryFgDisabled)
        ButtonVariant.Danger -> ButtonColors(dangerBg, dangerBgPressed, dangerFg, dangerFgPressed, dangerBorder, dangerBgDisabled, dangerFgDisabled)
        ButtonVariant.Outline -> ButtonColors(outlineBg, outlineBgPressed, outlineFg, outlineFgPressed, defaultBorder, outlineBgDisabled, outlineFgDisabled)
        ButtonVariant.Invisible -> ButtonColors(invisibleBg, invisibleBgPressed, invisibleFg, invisibleFg, Color.Transparent, invisibleBgDisabled, invisibleFgDisabled)
    }
}

/** A Primer button. While [loading] it shows a spinner and ignores taps. */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Default,
    size: ButtonSize = ButtonSize.Medium,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    count: Int? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = PrimerTheme.colors.button(variant)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val active = enabled && !loading
    val content = if (!enabled) colors.fgDisabled else if (pressed) colors.fgPressed else colors.fg
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = size.height)
            .clip(shape)
            .background(if (!enabled) colors.bgDisabled else if (pressed) colors.bgPressed else colors.bg)
            .border(1.dp, if (enabled) colors.border else Color.Transparent, shape)
            .clickable(interactions, indication = null, enabled = active, role = Role.Button, onClick = onClick)
            .padding(horizontal = size.padding, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            if (loading) Spinner(size = 16.dp, color = content) else if (leadingIcon != null) Octicon(leadingIcon, null)
            Text(text, style = PrimerTheme.typography.button, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (count != null) CounterLabel(formatCount(count))
            if (trailingIcon != null) Octicon(trailingIcon, null)
        }
    }
}

/** A button that only shows an icon. [contentDescription] names the action for screen readers. */
@Composable
fun IconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = PrimerTheme.colors.foreground.muted,
    enabled: Boolean = true,
    bordered: Boolean = false,
    iconSize: Dp = 20.dp,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = PrimerTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shape = RoundedCornerShape(6.dp)
    val background = when {
        pressed -> colors.control.transparentPressed
        bordered -> colors.button.defaultBg
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(if (bordered) 38.dp else 40.dp)
            .clip(shape)
            .background(background)
            .then(if (bordered) Modifier.border(BorderStroke(1.dp, colors.button.defaultBorder), shape) else Modifier)
            .combinedClickable(interactions, null, enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Octicon(icon, null, tint = if (enabled) tint else colors.foreground.disabled, size = iconSize)
    }
}

/** The `⋯` button that opens a menu. */
@Composable
fun KebabButton(onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String = "More options") {
    IconButton(Octicons.KebabHorizontal16, contentDescription, onClick, modifier, iconSize = 16.dp)
}

/** Tappable text in link color. */
@Composable
fun LinkText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, muted: Boolean = false) {
    Text(
        text = text,
        style = PrimerTheme.typography.button,
        color = if (muted) PrimerTheme.colors.foreground.muted else PrimerTheme.colors.foreground.link,
        modifier = modifier.clip(RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
    )
}
