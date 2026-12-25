package io.github.kuucheen.bettergithub.feature.projects.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import io.github.kuucheen.bettergithub.feature.projects.shared.ProjectStatusLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProjectRow(project: ProjectSummary, onClick: () -> Unit, menu: List<MenuItem> = emptyList()) {
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = {
            val colors = PrimerTheme.colors.foreground
            Octicon(
                if (project.isTemplate) Octicons.ProjectTemplate16 else Octicons.Project16,
                if (project.isClosed) "Closed" else "Open",
                Modifier.padding(top = 3.dp),
                tint = if (project.isClosed) colors.done else colors.open,
            )
        },
        trailing = if (menu.isEmpty()) {
            null
        } else {
            { ActionMenu(menu) { KebabButton(it, contentDescription = "Options for ${project.title}") } }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    project.title,
                    Modifier.weight(1f, fill = false),
                    style = PrimerTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Label(if (project.isPublic) "Public" else "Private")
            }
            project.description?.let {
                Text(
                    it,
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                "#${project.number} updated ${project.updatedAt.relativeTime()}",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                project.status?.let { ProjectStatusLabel(it) }
                IconText(plural(project.itemCount, "item"), Octicons.Rows16)
                if (project.isTemplate) IconText("Template", Octicons.ProjectTemplate16)
            }
        }
    }
}
