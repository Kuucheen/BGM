package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.AssigneePicker
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.MilestonePicker
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason
import io.github.kuucheen.bettergithub.core.ui.icon
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.feature.issues.milestones.Milestone

private enum class IssuePicker { Labels, Assignees, Milestone }

/** What can be done with a single issue right from the list, opened with a long press. */
@Composable
internal fun IssueActionsSheet(issue: IssueItem, model: IssueListModel, onSelect: () -> Unit, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val permissions = issue.permissions
    var picker by remember { mutableStateOf<IssuePicker?>(null) }
    val run = { action: () -> Unit ->
        action()
        onDismiss()
    }
    picker?.let { IssuePickers(it, listOf(issue), model, onDismiss) }
    if (picker != null) return
    BottomSheet(onDismiss, title = "${issue.subject.title} #${issue.subject.number}") {
        if (issue.isOpen && permissions.canClose) {
            ActionListItem(
                "Close as completed",
                icon = Octicons.CheckCircle16,
                onClick = { run { model.close(listOf(issue), IssueClosedStateReason.COMPLETED) } },
            )
            ActionListItem(
                "Close as not planned",
                icon = Octicons.Skip16,
                onClick = { run { model.close(listOf(issue), IssueClosedStateReason.NOT_PLANNED) } },
            )
        }
        if (!issue.isOpen && permissions.canReopen) {
            ActionListItem("Reopen issue", icon = Octicons.IssueReopened16, onClick = { run { model.reopen(listOf(issue)) } })
        }
        if (permissions.canLabel) ActionListItem("Labels", icon = Octicons.Tag16, onClick = { picker = IssuePicker.Labels })
        if (permissions.canAssign) ActionListItem("Assignees", icon = Octicons.Person16, onClick = { picker = IssuePicker.Assignees })
        if (permissions.canSetMilestone) {
            ActionListItem("Milestone", icon = Octicons.Milestone16, onClick = { picker = IssuePicker.Milestone })
        }
        if (permissions.canLabel || permissions.canAssign) {
            ActionListItem(
                "Select issues", description = "Change several at once", icon = Octicons.MultiSelect16, onClick = { run(onSelect) },
            )
        }
        ActionListItem("Copy link", icon = Octicons.Copy16, onClick = { run { copy(issue.subject.url, "Link copied") } })
        ActionListItem("Share", icon = Octicons.ShareAndroid16, onClick = { run { navigator.share(issue.subject.url) } })
    }
}

/** Replaces the bottom of the list while several issues are chosen. */
@Composable
internal fun SelectionBar(issues: List<IssueItem>, model: IssueListModel, modifier: Modifier = Modifier) {
    var picker by remember { mutableStateOf<IssuePicker?>(null) }
    val colors = PrimerTheme.colors
    Column(modifier.fillMaxWidth().background(colors.component.overlayBg).windowInsetsPadding(WindowInsets.navigationBars)) {
        Divider(color = colors.border.default)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Octicons.X16, "Cancel selection", model::clearSelection)
            Text(
                "${issues.size}",
                Modifier.weight(1f).semantics { contentDescription = "${issues.size} selected" },
                style = PrimerTheme.typography.titleMedium,
            )
            IconButton(Octicons.Tag16, "Labels", { picker = IssuePicker.Labels })
            IconButton(Octicons.Person16, "Assignees", { picker = IssuePicker.Assignees })
            IconButton(Octicons.Milestone16, "Milestone", { picker = IssuePicker.Milestone })
            ActionMenu(stateMenu(issues, model)) { open ->
                Button("Mark as", open, Modifier.padding(horizontal = 8.dp), trailingIcon = Octicons.TriangleDown16)
            }
        }
    }
    picker?.let { IssuePickers(it, issues, model) { picker = null } }
}

private fun stateMenu(issues: List<IssueItem>, model: IssueListModel): List<MenuItem> = listOf(
    MenuItem("Open", Octicons.IssueOpened16) { model.reopen(issues) },
    MenuItem("Completed", Octicons.CheckCircle16) { model.close(issues, IssueClosedStateReason.COMPLETED) },
    MenuItem("Not planned", Octicons.Skip16) { model.close(issues, IssueClosedStateReason.NOT_PLANNED) },
)

@Composable
private fun IssuePickers(picker: IssuePicker, issues: List<IssueItem>, model: IssueListModel, onDismiss: () -> Unit) {
    // Refreshing the list can take the chosen issues away.
    val repo = issues.firstOrNull()?.subject?.repo ?: return
    when (picker) {
        IssuePicker.Labels -> {
            val common = issues.inCommon(LabelUi::id) { it.labels }
            LabelPicker(repo, common, { model.changeLabels(issues, common, it) }, onDismiss)
        }
        IssuePicker.Assignees -> {
            val common = issues.inCommon(ActorUi::id) { it.assignees }
            AssigneePicker(repo, common, { model.changeAssignees(issues, common, it) }, onDismiss)
        }
        IssuePicker.Milestone -> {
            val common = issues.first().milestone.takeIf { milestone -> issues.all { it.milestone?.id == milestone?.id } }
            MilestonePicker(repo, common, { model.setMilestone(issues, it) }, onDismiss)
        }
    }
}
