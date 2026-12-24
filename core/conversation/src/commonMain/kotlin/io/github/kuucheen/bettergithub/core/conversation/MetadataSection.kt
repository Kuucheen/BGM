package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState

private enum class Picker { Reviewers, Assignees, Labels, Type, Projects, Milestone, Linked, Branch, Lock }

/**
 * The sidebar of an issue or pull request as a card that can be folded up. Everything the viewer may change opens the
 * matching picker. [title] is the title of the issue, which new branches are named after.
 */
@Composable
fun MetadataSection(
    metadata: SubjectMetadata,
    controller: MetadataController,
    title: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    BorderBox(modifier) {
        SummaryRow(metadata, expanded, onClick = { expanded = !expanded })
        if (expanded) MetadataRows(metadata, controller, open = { picker = it })
    }
    picker?.let { MetadataPicker(it, metadata, controller, title, onDismiss = { picker = null }) }
}

@Composable
private fun SummaryRow(metadata: SubjectMetadata, expanded: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = if (expanded) "Hide details" else "Show details", onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (expanded) "Details" else metadata.summary(),
            Modifier.weight(1f),
            style = PrimerTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!expanded) AvatarStack(metadata.assignees.mapNotNull { it.avatarUrl }, size = 22.dp)
        Octicon(if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16, null, tint = muted)
    }
}

/** What is worth knowing without unfolding the card. Labels are already part of the header of the screen. */
internal fun SubjectMetadata.summary(): String {
    val waiting = reviewers.count { it.state == null }
    return listOfNotNull(
        milestone?.title,
        projects?.firstOrNull()?.let { item -> item.status?.let { "${item.project.title}: ${it.name}" } ?: item.project.title },
        if (waiting > 0) "${plural(waiting, "review")} requested" else null,
        if (assignees.isEmpty()) "No one assigned" else null,
    ).joinToString(" · ").ifEmpty { "Details" }
}

@Composable
private fun ColumnScope.MetadataRows(metadata: SubjectMetadata, controller: MetadataController, open: (Picker) -> Unit) {
    val permissions = metadata.permissions
    val isPull = metadata.subject.kind == SubjectKind.PullRequest
    if (isPull) {
        MetadataRow("Reviewers", { open(Picker.Reviewers) }.takeIf { permissions.canRequestReviews }) { Reviewers(metadata, controller) }
    }
    MetadataRow("Assignees", { open(Picker.Assignees) }.takeIf { permissions.canAssign }) {
        if (metadata.assignees.isEmpty()) EmptyValue("No one assigned") else People(metadata.assignees)
    }
    MetadataRow("Labels", { open(Picker.Labels) }.takeIf { permissions.canLabel }) { Labels(metadata) }
    if (metadata.issueType != null || permissions.canSetType) {
        MetadataRow("Type", { open(Picker.Type) }.takeIf { permissions.canSetType }) {
            metadata.issueType?.let { IssueTypeLabel(it) } ?: EmptyValue("No type")
        }
    }
    if (metadata.projects != null) {
        MetadataRow("Projects", { open(Picker.Projects) }.takeIf { permissions.canEditProjects }) {
            Projects(metadata.projects, controller)
        }
    }
    MetadataRow("Milestone", { open(Picker.Milestone) }.takeIf { permissions.canSetMilestone }) { Milestone(metadata) }
    MetadataRow("Development", { open(Picker.Linked) }.takeIf { permissions.canLink }) {
        Development(metadata, controller, onCreateBranch = { open(Picker.Branch) }.takeIf { permissions.canLink && !isPull })
    }
    if (permissions.canSubscribe) {
        MetadataRow("Notifications") {
            Button(
                text = if (metadata.isSubscribed) "Unsubscribe" else "Subscribe",
                onClick = { controller.setSubscribed(metadata, !metadata.isSubscribed) },
                leadingIcon = if (metadata.isSubscribed) Octicons.BellSlash16 else Octicons.Bell16,
                size = ButtonSize.Small,
            )
        }
    }
    MetadataRow(plural(metadata.participantCount, "participant")) { Participants(metadata) }
    if (permissions.canLock) LockRow(metadata, controller, onLock = { open(Picker.Lock) })
}

/** A title with its value below. With [onEdit] the gear github.com has there as well. */
@Composable
private fun MetadataRow(title: String, onEdit: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Divider()
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, bottom = 12.dp)) {
        Row(Modifier.heightIn(min = if (onEdit == null) 36.dp else 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = PrimerTheme.typography.caption, color = muted)
            if (onEdit != null) IconButton(Octicons.Gear16, "Edit ${title.lowercase()}", onEdit, iconSize = 16.dp)
        }
        Column(Modifier.padding(end = 12.dp)) { content() }
    }
}

@Composable
private fun EmptyValue(text: String) = Text(text, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun People(people: List<ActorUi>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) { people.forEach { Person(it) } }
}

@Composable
private fun Person(actor: ActorUi, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    Row(modifier.clickable { navigator.openActor(actor) }.heightIn(min = 36.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Avatar(actor.avatarUrl, null, size = 22.dp, square = actor.hasSquareAvatar)
        Text(actor.displayName, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Reviewers(metadata: SubjectMetadata, controller: MetadataController) {
    if (metadata.reviewers.isEmpty()) return EmptyValue("No reviews")
    val colors = PrimerTheme.colors.foreground
    val requested = metadata.reviewers.filter { it.state == null }.map { it.actor }
    val navigator = LocalNavigator.current
    metadata.reviewers.forEach { reviewer ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Person(reviewer.actor, Modifier.weight(1f))
            if (reviewer.isCodeOwner) Octicon(Octicons.ShieldLock16, "Code owner", tint = colors.muted)
            if (reviewer.state != null && metadata.permissions.canRequestReviews && reviewer.actor.kind != ActorKind.Mannequin) {
                IconButton(
                    Octicons.Sync16,
                    "Request a new review from ${reviewer.actor.displayName}",
                    { controller.setReviewRequests(metadata, requested + reviewer.actor) },
                    iconSize = 16.dp,
                )
            }
            val (icon, text, color) = when (reviewer.state) {
                null -> Triple(Octicons.DotFill16, "Awaiting review", colors.attention)
                PullRequestReviewState.APPROVED -> Triple(Octicons.Check16, "Approved these changes", colors.success)
                PullRequestReviewState.CHANGES_REQUESTED -> Triple(Octicons.FileDiff16, "Requested changes", colors.danger)
                else -> Triple(Octicons.Comment16, "Left review comments", colors.muted)
            }
            val url = reviewer.reviewUrl
            if (url == null) {
                Octicon(icon, text, Modifier.padding(12.dp), color)
            } else {
                IconButton(icon, text, { navigator.openUrl(url) }, tint = color, iconSize = 16.dp)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Labels(metadata: SubjectMetadata) {
    if (metadata.labels.isEmpty()) return EmptyValue("None yet")
    val navigator = LocalNavigator.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        metadata.labels.forEach { label ->
            IssueLabel(label.name, label.color, onClick = { navigator.navigate(metadata.subject.listRoute("label:\"${label.name}\"")) })
        }
    }
}

/** The list the issue or pull request is in, filtered by [filter]. */
private fun SubjectRef.listRoute(filter: String): Route =
    if (kind == SubjectKind.PullRequest) Route.Pulls(repo, "is:pr is:open $filter") else Route.Issues(repo, "is:issue is:open $filter")

@Composable
private fun Projects(items: List<ProjectItemUi>, controller: MetadataController) {
    if (items.isEmpty()) return EmptyValue("None yet")
    val navigator = LocalNavigator.current
    items.forEach { item ->
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Octicon(Octicons.Table16, null, tint = PrimerTheme.colors.foreground.muted)
            val route = Route.Project(item.project.owner, item.project.number, item.project.isOrgProject)
            LinkText(item.project.title, { navigator.navigate(route) }, Modifier.weight(1f))
            if (item.project.canUpdate && item.statusOptions.isNotEmpty()) {
                StatusMenu(item, onChoose = { controller.setProjectStatus(item, it) })
            } else {
                item.status?.let { ProjectStatusLabel(it) }
            }
        }
    }
}

@Composable
private fun StatusMenu(item: ProjectItemUi, onChoose: (ProjectStatusUi?) -> Unit) {
    val options = item.statusOptions.map { option -> MenuItem(option.name, selected = option.id == item.status?.id) { onChoose(option) } }
    val clear = MenuItem("No status", selected = item.status == null, startsGroup = true) { onChoose(null) }
    ActionMenu(options + clear) { open ->
        Row(
            Modifier.clickable(onClickLabel = "Change status", onClick = open).heightIn(min = 40.dp),
            Arrangement.spacedBy(4.dp),
            Alignment.CenterVertically,
        ) {
            item.status?.let { ProjectStatusLabel(it) } ?: EmptyValue("No status")
            Octicon(Octicons.TriangleDown16, null, tint = PrimerTheme.colors.foreground.muted)
        }
    }
}

@Composable
private fun Milestone(metadata: SubjectMetadata) {
    val milestone = metadata.milestone ?: return EmptyValue("No milestone")
    val navigator = LocalNavigator.current
    Column(
        Modifier.fillMaxWidth().clickable { navigator.navigate(Route.Milestone(metadata.subject.repo, milestone.number)) },
        Arrangement.spacedBy(8.dp),
    ) {
        ProgressBar(milestone.progress)
        Text(milestone.title, style = PrimerTheme.typography.titleSmall)
        Text(milestone.summary(), style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
}

@Composable
private fun Development(metadata: SubjectMetadata, controller: MetadataController, onCreateBranch: (() -> Unit)?) {
    val navigator = LocalNavigator.current
    val isPull = metadata.subject.kind == SubjectKind.PullRequest
    if (metadata.linked.isEmpty() && metadata.branches.isEmpty()) {
        EmptyValue(if (isPull) "Successfully merging this pull request may close issues linked here." else "No branches or pull requests")
    }
    metadata.linked.forEach { LinkedSubjectRow(it, metadata.subject.repo) }
    metadata.branches.forEach { branch ->
        Row(Modifier.heightIn(min = 44.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Octicon(Octicons.GitBranch16, null, tint = PrimerTheme.colors.foreground.muted)
            BranchName(
                branch.name,
                Modifier.weight(1f, fill = false),
                onClick = { navigator.navigate(Route.Tree(branch.repo, branch.name)) },
            )
            if (metadata.permissions.canLink) {
                IconButton(Octicons.X16, "Unlink branch", { controller.unlinkBranch(metadata, branch) }, iconSize = 16.dp)
            }
        }
    }
    if (onCreateBranch != null) LinkText("Create a branch", onCreateBranch, Modifier.padding(vertical = 12.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Participants(metadata: SubjectMetadata) {
    val navigator = LocalNavigator.current
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        metadata.participants.forEach {
            Avatar(it.avatarUrl, it.displayName, size = 30.dp, square = it.hasSquareAvatar, onClick = { navigator.openActor(it) })
        }
        val more = metadata.participantCount - metadata.participants.size
        if (more > 0) EmptyValue("and $more more")
    }
}

@Composable
private fun LockRow(metadata: SubjectMetadata, controller: MetadataController, onLock: () -> Unit) {
    MetadataRow(if (metadata.isLocked) "This conversation is locked" else "Moderation") {
        Button(
            text = if (metadata.isLocked) "Unlock conversation" else "Lock conversation",
            onClick = { if (metadata.isLocked) controller.unlock(metadata) else onLock() },
            leadingIcon = if (metadata.isLocked) Octicons.Unlock16 else Octicons.Lock16,
            size = ButtonSize.Small,
        )
    }
}

@Composable
private fun MetadataPicker(
    picker: Picker,
    metadata: SubjectMetadata,
    controller: MetadataController,
    title: String,
    onDismiss: () -> Unit,
) {
    val subject = metadata.subject
    val repo = subject.repo
    when (picker) {
        Picker.Reviewers -> ReviewerPicker(
            repo,
            subject.id,
            metadata.reviewers.filter { it.state == null }.map { it.actor },
            { controller.setReviewRequests(metadata, it) },
            onDismiss,
        )
        Picker.Assignees -> AssigneePicker(repo, metadata.assignees, { controller.setAssignees(metadata, it) }, onDismiss, subject.id)
        Picker.Labels -> LabelPicker(repo, metadata.labels, { controller.setLabels(metadata, it) }, onDismiss)
        Picker.Type -> IssueTypePicker(repo, metadata.issueType, { controller.setIssueType(metadata, it) }, onDismiss)
        Picker.Projects -> ProjectPicker(
            repo,
            metadata.projects.orEmpty().map { it.project },
            { controller.setProjects(metadata, it) },
            onDismiss,
        )
        Picker.Milestone -> MilestonePicker(repo, metadata.milestone, { controller.setMilestone(metadata, it) }, onDismiss)
        Picker.Linked -> {
            val other = if (subject.kind == SubjectKind.PullRequest) SubjectKind.Issue else SubjectKind.PullRequest
            LinkedSubjectPicker(repo, other, metadata.linked, { controller.setLinked(metadata, it) }, onDismiss)
        }
        Picker.Branch -> CreateBranchDialog(
            repo,
            subject.number,
            title,
            { name, oid -> controller.createBranch(metadata, name, oid) },
            onDismiss,
        )
        Picker.Lock -> LockSheet(onLock = { controller.lock(metadata, it) }, onDismiss = onDismiss)
    }
}
