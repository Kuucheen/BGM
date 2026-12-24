package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** A form field that shows the chosen value and opens a picker. Without a [value] it shows [placeholder]. */
@Composable
internal fun SelectField(
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val colors = PrimerTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PrimerShape)
            .background(if (enabled) colors.background.default else colors.control.bgDisabled)
            .border(1.dp, colors.control.border, PrimerShape)
            .clickable(enabled = enabled, role = Role.DropdownList, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Octicon(icon, null, tint = colors.control.icon)
        Text(
            value ?: placeholder,
            Modifier.weight(1f),
            color = if (value != null && enabled) colors.foreground.default else colors.control.fgPlaceholder,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (loading) Spinner(size = 16.dp) else Octicon(Octicons.TriangleDown16, null, tint = colors.foreground.muted)
    }
}

/** One entry of a [MenuField]. */
internal class MenuOption<T>(val value: T, val title: String, val description: String? = null)

/** A [SelectField] for a handful of [options], which open as a menu. */
@Composable
internal fun <T> MenuField(
    options: List<MenuOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Select",
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val items = options.map { option ->
        MenuItem(option.title, description = option.description, selected = option.value == selected) { onSelect(option.value) }
    }
    ActionMenu(items, modifier) { open ->
        SelectField(options.firstOrNull { it.value == selected }?.title, placeholder, open, icon = icon, enabled = enabled, loading = loading)
    }
}
