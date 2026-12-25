package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.AssigneePicker
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeLabel
import io.github.kuucheen.bettergithub.core.conversation.IssueTypePicker
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.conversation.MilestonePicker
import io.github.kuucheen.bettergithub.core.conversation.ProjectPicker
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.issues.milestones.Milestone

private enum class Extra { Assignees, Labels, Type, Projects, Milestone }

/** Assignees, labels and everything else that can be set right when creating an issue. */
@Composable
internal fun ExtrasCard(repo: RepoId, extras: IssueExtras, onChange: (IssueExtras) -> Unit) {
    var open by remember { mutableStateOf<Extra?>(null) }
    BorderBox {
        ExtraRow(
            "Assignees", Octicons.Person16, extras.assignees.joinToString { it.login }.ifEmpty { "No one" }, { open = Extra.Assignees },
        )
        Divider()
        ExtraRow("Labels", Octicons.Tag16, "None".takeIf { extras.labels.isEmpty() }, { open = Extra.Labels }) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                extras.labels.forEach { IssueLabel(it.name, it.color) }
            }
        }
        Divider()
        ExtraRow("Type", Octicons.IssueOpened16, "None".takeIf { extras.type == null }, { open = Extra.Type }) {
            extras.type?.let { IssueTypeLabel(it, Modifier.padding(top = 6.dp)) }
        }
        Divider()
        ExtraRow("Projects", Octicons.Table16, extras.projects.joinToString { it.title }.ifEmpty { "None" }, { open = Extra.Projects })
        Divider()
        ExtraRow("Milestone", Octicons.Milestone16, extras.milestone?.title ?: "None", { open = Extra.Milestone })
    }
    val close = { open = null }
    when (open) {
        Extra.Assignees -> AssigneePicker(repo, extras.assignees, { onChange(extras.copy(assignees = it)) }, close)
        Extra.Labels -> LabelPicker(repo, extras.labels, { onChange(extras.copy(labels = it)) }, close)
        Extra.Type -> IssueTypePicker(repo, extras.type, { onChange(extras.copy(type = it)) }, close)
        Extra.Projects -> ProjectPicker(repo, extras.projects, { onChange(extras.copy(projects = it)) }, close)
        Extra.Milestone -> MilestonePicker(repo, extras.milestone, { onChange(extras.copy(milestone = it)) }, close)
        null -> Unit
    }
}

@Composable
private fun ExtraRow(title: String, icon: ImageVector, value: String?, onClick: () -> Unit, content: @Composable () -> Unit = {}) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, null, tint = muted) },
        trailing = { Octicon(Octicons.ChevronRight16, null, tint = muted) },
    ) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        if (value != null) Text(value, style = PrimerTheme.typography.bodySmall, color = muted) else content()
    }
}
