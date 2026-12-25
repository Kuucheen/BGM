package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

val PrimerShape = RoundedCornerShape(6.dp)

@Composable
fun Divider(modifier: Modifier = Modifier, color: Color = PrimerTheme.colors.border.muted) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** Primer's `Box`: a bordered card with an optional gray header. */
@Composable
fun BorderBox(
    modifier: Modifier = Modifier,
    header: (@Composable RowScope.() -> Unit)? = null,
    borderColor: Color = PrimerTheme.colors.border.default,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PrimerTheme.colors
    Column(modifier.fillMaxWidth().clip(PrimerShape).background(colors.background.default).border(1.dp, borderColor, PrimerShape)) {
        if (header != null) {
            Row(
                modifier = Modifier.fillMaxWidth().background(colors.background.muted).padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(LocalTextStyle provides PrimerTheme.typography.titleSmall) { header() }
            }
            Divider(color = borderColor)
        }
        content()
    }
}

/** The heading above a group of rows, with an optional action such as "See all" on the right. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, count: Int? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = PrimerTheme.typography.titleSmall)
            if (count != null) CounterLabel(count)
        }
        action?.invoke()
    }
}

/**
 * Primer's `ActionList.Item`: the row used in lists, menus and settings.
 *
 * Use the slots for rich content, or the shorter overload below for icon, text and description.
 */
@Composable
fun ActionListItem(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    danger: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    verticalAlignment: Alignment.Vertical = Alignment.CenterVertically,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = PrimerTheme.colors
    val foreground = when {
        !enabled -> colors.foreground.disabled
        danger -> colors.foreground.danger
        else -> colors.foreground.default
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (selected) colors.control.transparentSelected else Color.Transparent)
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(enabled = enabled, onLongClick = onLongClick, onClick = { onClick?.invoke() })
                } else {
                    Modifier
                },
            )
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = verticalAlignment,
    ) {
        CompositionLocalProvider(LocalContentColor provides foreground) {
            leading?.invoke()
            Column(Modifier.weight(1f), content = content)
            trailing?.invoke()
        }
    }
}

@Composable
fun ActionListItem(
    text: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    danger: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    ActionListItem(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        selected = selected,
        danger = danger,
        leading = icon?.let {
            {
                val tint = iconTint ?: if (danger || !enabled) LocalContentColor.current else PrimerTheme.colors.foreground.muted
                Octicon(it, null, tint = tint, size = 18.dp)
            }
        },
        trailing = trailing,
    ) {
        Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (description != null) {
            Text(description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

/** An [ActionListItem] that leads to another screen: colored icon tile, title, count and chevron. */
@Composable
fun NavigationRow(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconColor: Color = PrimerTheme.colors.foreground.muted,
    count: Int? = null,
    value: String? = null,
) {
    ActionListItem(
        text = text,
        modifier = modifier,
        icon = icon,
        iconTint = iconColor,
        onClick = onClick,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (count != null) CounterLabel(count)
                if (value != null) {
                    Text(
                        value,
                        Modifier.widthIn(max = 180.dp),
                        color = PrimerTheme.colors.foreground.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Octicon(Octicons.ChevronRight16, null, tint = PrimerTheme.colors.foreground.muted)
            }
        },
    )
}

/** One event on the vertical line that runs through issue and pull request timelines. */
@Composable
fun TimelineItem(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    iconColor: Color = PrimerTheme.colors.foreground.muted,
    badgeColor: Color = PrimerTheme.colors.component.timelineBadgeBg,
    badgeSize: Dp = 32.dp,
    drawLineAbove: Boolean = true,
    drawLineBelow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val line = PrimerTheme.colors.border.muted
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(badgeSize).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            if (drawLineAbove) Box(Modifier.width(2.dp).height(8.dp).background(line))
            if (drawLineBelow) Box(Modifier.padding(top = 8.dp).width(2.dp).fillMaxHeight().background(line))
            Box(
                Modifier.padding(top = 8.dp).size(badgeSize).background(PrimerTheme.colors.background.default, CircleShape)
                    .padding(2.dp).background(badgeColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Octicon(icon, null, tint = iconColor) }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 14.dp, bottom = 8.dp), content = content)
    }
}
