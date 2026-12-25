package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.formatDays
import io.github.kuucheen.bettergithub.feature.projects.model.formatNumber
import io.github.kuucheen.bettergithub.feature.projects.model.today
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.sumOf

/** Color, name and number of items of a group. */
@Composable
internal fun GroupTitle(group: ItemGroup, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val person = (group.value as? FieldValue.People)?.people?.singleOrNull()
        when {
            group.option != null -> OptionDot(group.option.color)
            person != null -> Avatar(person.avatarUrl, null)
            group.iteration != null -> Octicon(Octicons.Iterations16, null, tint = PrimerTheme.colors.foreground.muted)
        }
        Text(
            group.title,
            Modifier.weight(1f, fill = false),
            style = PrimerTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        CounterLabel(group.items.size)
        group.iteration?.let {
            if (today() in it) Label("Current", variant = LabelVariant.Accent)
            Text(
                formatDays(it.startDate, it.endDate),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
            )
        }
    }
}

/** `Estimate: 12  Hours: 40`. */
@Composable
internal fun Sums(group: ItemGroup, fields: List<ProjectField>, modifier: Modifier = Modifier) {
    if (fields.isEmpty()) return
    Text(
        fields.joinToString("   ") { "${it.name}: ${formatNumber(group.items.sumOf(it))}" },
        modifier,
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
internal fun AddItemRow(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).height(44.dp).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Plus16, null, tint = muted)
        Text("Add item", color = muted)
    }
}

/** The header of a group in a table or roadmap. Tapping it shows or hides the items. */
@Composable
internal fun GroupHeader(group: ItemGroup, sums: List<ProjectField>, isCollapsed: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted).clickable(onClick = onToggle).heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(
            if (isCollapsed) Octicons.ChevronRight16 else Octicons.ChevronDown16,
            if (isCollapsed) "Show items" else "Hide items",
            tint = PrimerTheme.colors.foreground.muted,
        )
        Column(Modifier.weight(1f)) {
            GroupTitle(group)
            Sums(group, sums)
        }
    }
}
