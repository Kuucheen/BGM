package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectRow
import io.github.kuucheen.bettergithub.core.conversation.TIMELINE_PADDING
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.IconText
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Sub-issues and dependencies below the text of the issue. Shows nothing when there are none. */
@Composable
internal fun RelationsCards(issue: IssueDetails, model: IssueModel) {
    val relations = issue.relations
    if (relations.subIssues.isEmpty() && !relations.hasDependencies) return
    Column(Modifier.padding(horizontal = TIMELINE_PADDING, vertical = 8.dp), Arrangement.spacedBy(16.dp)) {
        if (relations.subIssues.isNotEmpty()) SubIssuesCard(issue, model.relations)
        if (relations.hasDependencies) DependenciesCard(issue, model.relations)
    }
}

@Composable
private fun SubIssuesCard(issue: IssueDetails, controller: RelationsController) {
    val progress = issue.relations.progress
    val children = issue.relations.subIssues
    BorderBox(
        header = {
            Text("Sub-issues", Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
            Text(
                "${progress.completed} of ${progress.total}",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        },
    ) {
        ProgressBar(
            progress.completed.toFloat() / progress.total,
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            PrimerTheme.colors.background.doneEmphasis,
            height = 6.dp,
        )
        children.forEachIndexed { index, child ->
            Divider()
            RelatedRow(child, issue, "Options for sub-issue") {
                buildList {
                    if (index > 0) add(MenuItem("Move up", Octicons.ArrowUp16) { controller.moveSubIssue(issue, child, -1) })
                    if (index < children.lastIndex) add(
                        MenuItem("Move down", Octicons.ArrowDown16) { controller.moveSubIssue(issue, child, 1) },
                    )
                    val remove = { controller.removeSubIssue(issue, child) }
                    add(MenuItem("Remove sub-issue", Octicons.X16, danger = true, startsGroup = true, onClick = remove))
                }
            }
        }
    }
}

@Composable
private fun DependenciesCard(issue: IssueDetails, controller: RelationsController) {
    BorderBox(header = { Text("Relationships", style = PrimerTheme.typography.titleSmall) }) {
        Dependencies("Blocked by", Octicons.Blocked16, issue.relations.blockedBy, issue) { controller.removeBlockedBy(issue, it) }
        if (issue.relations.blockedBy.isNotEmpty() && issue.relations.blocking.isNotEmpty()) Divider()
        Dependencies("Blocking", Octicons.NoEntry16, issue.relations.blocking, issue) { controller.removeBlocking(issue, it) }
    }
}

@Composable
private fun Dependencies(
    title: String,
    icon: ImageVector,
    others: List<RelatedIssueUi>,
    issue: IssueDetails,
    onRemove: (RelatedIssueUi) -> Unit,
) {
    if (others.isEmpty()) return
    IconText(title, icon, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), iconColor = PrimerTheme.colors.foreground.danger)
    others.forEach { other ->
        RelatedRow(other, issue, "Options for relationship") { listOf(MenuItem("Remove", Octicons.X16, danger = true) { onRemove(other) }) }
    }
}

@Composable
private fun RelatedRow(related: RelatedIssueUi, issue: IssueDetails, menuDescription: String, menu: () -> List<MenuItem>) {
    val canRelate = issue.permissions.canRelate
    LinkedSubjectRow(related.subject, issue.subject.repo, Modifier.padding(start = 16.dp, end = if (canRelate) 4.dp else 16.dp)) {
        if (related.progress.total > 0) IconText("${related.progress.completed}/${related.progress.total}", Octicons.IssueTracks16)
        if (canRelate) ActionMenu(menu()) { KebabButton(it, contentDescription = menuDescription) }
    }
}

private enum class Relation(val title: String, val icon: ImageVector) {
    SubIssue("Add existing issue as sub-issue", Octicons.IssueTracks16),
    Parent("Add parent", Octicons.IssueTrackedBy16),
    BlockedBy("Mark as blocked by", Octicons.Blocked16),
    Blocking("Mark as blocking", Octicons.NoEntry16),
}

/** Lets the user connect the issue with another one, or create a new one below it. */
@Composable
internal fun RelationsSheet(issue: IssueDetails, model: IssueModel, onDismiss: () -> Unit) {
    var relation by rememberSaveable { mutableStateOf<Relation?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val chosen = relation
    when {
        creating -> SubIssueEditor(model::createSubIssue, onDismiss)
        chosen != null -> IssuePicker(chosen.title, issue.subject, onDismiss) { other ->
            when (chosen) {
                Relation.SubIssue -> model.relations.addSubIssue(issue, other)
                Relation.Parent -> model.relations.setParent(issue, other)
                Relation.BlockedBy -> model.relations.addBlockedBy(issue, other)
                Relation.Blocking -> model.relations.addBlocking(issue, other)
            }
        }
        else -> BottomSheet(onDismiss, title = "Sub-issues and relationships") {
            if (issue.permissions.canCreate) ActionListItem("Create sub-issue", icon = Octicons.Plus16, onClick = { creating = true })
            Relation.entries.filter { it != Relation.Parent || issue.relations.parent == null }.forEach { option ->
                ActionListItem(option.title, icon = option.icon, onClick = { relation = option })
            }
            issue.relations.parent?.let { parent ->
                ActionListItem(
                    "Remove parent",
                    description = "#${parent.subject.number} ${parent.subject.title}",
                    icon = Octicons.X16,
                    onClick = {
                        model.relations.setParent(issue, null)
                        onDismiss()
                    },
                )
            }
        }
    }
}

/** Title and text of a new sub-issue. */
@Composable
private fun SubIssueEditor(onCreate: suspend (title: String, body: String) -> Unit, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val create: () -> Unit = {
        saving = true
        scope.launch {
            try {
                onCreate(title.trim(), body)
                onDismiss()
            } catch (e: GitHubException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
    BottomSheet(onDismiss, title = "Create sub-issue") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            error?.let { Banner(it, variant = BannerVariant.Critical) }
            FormField("Title", required = true) { TextInput(title, { title = it }, placeholder = "Title", enabled = !saving) }
            FormField("Description") { TextInput(body, { body = it }, placeholder = "Add a description", enabled = !saving, minLines = 5) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button("Cancel", onDismiss)
                Button("Create", create, variant = ButtonVariant.Primary, enabled = title.isNotBlank(), loading = saving)
            }
        }
    }
}
