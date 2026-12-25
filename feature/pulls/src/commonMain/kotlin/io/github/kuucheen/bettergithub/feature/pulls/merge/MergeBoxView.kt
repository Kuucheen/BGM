package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestBranchUpdateMethod
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.pulls.checks.Check
import io.github.kuucheen.bettergithub.feature.pulls.checks.CheckRow
import io.github.kuucheen.bettergithub.feature.pulls.checks.ChecksModel
import io.github.kuucheen.bettergithub.feature.pulls.checks.WorkflowApproval
import io.github.kuucheen.bettergithub.feature.pulls.checks.byUrgency
import io.github.kuucheen.bettergithub.feature.pulls.checks.jobRoute
import io.github.kuucheen.bettergithub.feature.pulls.checks.withExpected
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullDetail
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullModels

/** How many checks the merge box lists before it refers to the "Checks" tab. */
private const val MOST_LISTED_CHECKS = 8

/** The box below the timeline that says what is missing before merging, with the buttons to do something about it. */
@Composable
fun MergeBoxView(pull: PullDetail, models: PullModels, onOpenChecks: () -> Unit, modifier: Modifier = Modifier) {
    val state by models.merge.status.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> SkeletonBox(modifier.fillMaxWidth().height(120.dp), PrimerShape)
        is LoadState.Failed -> BorderBox(modifier) {
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text("The merge status couldn't be loaded. ${current.error.message}", Modifier.weight(1f))
                Button("Try again", models.merge.status::refresh)
            }
        }
        is LoadState.Loaded ->
            if (current.value.state.isFinished) FinishedBox(pull, current.value, models.merge, modifier)
            else OpenBox(pull, current.value, models, onOpenChecks, modifier)
    }
}

/** The outcome of the merge box in one line, for the top of the page. */
@Composable
fun MergeSummaryRow(models: PullModels, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val status by models.merge.status.state.collectAsStateWithLifecycle()
    val checks by models.checks.checks.state.collectAsStateWithLifecycle()
    val box = remember(status, checks) { status.valueOrNull?.mergeBox(checks.valueOrNull) } ?: return
    val headline = box.headline()
    val (icon, tint) = headline.tone.look(MergeTopic.Mergeability)
    BorderBox(modifier) {
        ActionListItem(
            headline.title,
            description = headline.description,
            icon = icon,
            iconTint = tint,
            onClick = onClick,
            trailing = { Octicon(Octicons.MoveToEnd16, null, tint = PrimerTheme.colors.foreground.muted) },
        )
    }
}

@Composable
private fun OpenBox(pull: PullDetail, status: MergeStatus, models: PullModels, onOpenChecks: () -> Unit, modifier: Modifier) {
    val checks by models.checks.checks.state.collectAsStateWithLifecycle()
    Column(modifier, Arrangement.spacedBy(12.dp)) {
        if (status.permissions.canMerge) PendingWorkflows(models.checks)
        MergeSections(pull.metadata.subject, status, checks.valueOrNull, models.merge, onOpenChecks)
    }
}

/** The merge box of an open pull request. [checks] is null while they are loading. */
@Composable
internal fun MergeSections(pull: SubjectRef, status: MergeStatus, checks: List<Check>?, model: MergeModel, onOpenChecks: () -> Unit) {
    val box = remember(status, checks) { status.mergeBox(checks) }
    val border = PrimerTheme.colors.border
    BorderBox(borderColor = if (box.tone == MergeTone.Success) border.successEmphasis else border.default) {
        box.sections.forEachIndexed { index, section ->
            if (index > 0) Divider()
            if (section.topic == MergeTopic.Checks) {
                ChecksSection(section, pull.repo, checks.orEmpty().withExpected(status.rules.checks), onOpenChecks)
            } else {
                Section(section) { SectionButtons(section.topic, pull, status, model) }
            }
        }
        MergeButtons(pull.number, status, box, model)
    }
}

@Composable
private fun PendingWorkflows(model: ChecksModel) {
    val state by model.awaitingApproval.state.collectAsStateWithLifecycle()
    val runs = state.valueOrNull.orEmpty()
    if (runs.isNotEmpty()) WorkflowApproval(model, runs)
}

/** Icon and color for a section. Neutral ones show what they are about. */
@Composable
private fun MergeTone.look(topic: MergeTopic): Pair<ImageVector, Color> {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        MergeTone.Success -> Octicons.CheckCircleFill16 to colors.success
        MergeTone.Pending -> Octicons.DotFill16 to colors.attention
        MergeTone.Blocking ->
            if (topic == MergeTopic.Conflicts) Octicons.AlertFill16 to colors.attention else Octicons.XCircleFill16 to colors.danger
        MergeTone.Neutral -> when (topic) {
            MergeTopic.AutoMerge -> Octicons.GitMerge16
            MergeTopic.Draft -> Octicons.GitPullRequestDraft16
            MergeTopic.Reviews -> Octicons.CodeReview16
            else -> Octicons.Alert16
        } to colors.muted
    }
}

@Composable
private fun Section(
    section: MergeSection,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    below: @Composable () -> Unit = {},
) {
    val (icon, tint) = section.tone.look(section.topic)
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(12.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Octicon(icon, null, Modifier.padding(top = 3.dp), tint = tint)
        Column(Modifier.weight(1f)) {
            Text(section.title, style = PrimerTheme.typography.titleSmall)
            Text(section.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            below()
        }
        trailing?.invoke()
    }
}

@Composable
private fun Section(section: MergeSection, below: @Composable () -> Unit) = Section(section, trailing = null, onClick = null, below = below)

/** Lists the most urgent checks. Failures are visible without opening it. */
@Composable
private fun ChecksSection(section: MergeSection, repo: RepoId, checks: List<Check>, onOpenChecks: () -> Unit) {
    val navigator = LocalNavigator.current
    var expanded by rememberSaveable(section.tone) { mutableStateOf(section.tone == MergeTone.Blocking) }
    val chevron = if (expanded) Octicons.ChevronUp16 else Octicons.ChevronDown16
    Section(
        section,
        trailing = { Octicon(chevron, if (expanded) "Hide checks" else "Show checks", tint = PrimerTheme.colors.foreground.muted) },
        onClick = { expanded = !expanded },
    ) {}
    if (!expanded) return
    checks.byUrgency().take(MOST_LISTED_CHECKS).forEach { check ->
        Divider()
        CheckRow(check, onClick = { check.jobRoute(repo)?.let(navigator::navigate) ?: onOpenChecks() })
    }
    Divider()
    ActionListItem(
        if (checks.size > MOST_LISTED_CHECKS) "View all ${checks.size} checks" else "View details",
        icon = Octicons.Checklist16,
        onClick = onOpenChecks,
    )
}

@Composable
private fun SectionButtons(topic: MergeTopic, pull: SubjectRef, status: MergeStatus, model: MergeModel) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    val below = Modifier.padding(top = 8.dp)
    when (topic) {
        MergeTopic.Conflicts -> if (status.head.canPush) {
            val open = { navigator.webUrl(Route.Pull(pull.repo, pull.number))?.let { navigator.openInBrowser("$it/conflicts") } ?: Unit }
            Button("Resolve conflicts on github.com", open, below, trailingIcon = Octicons.LinkExternal16)
        }
        MergeTopic.Outdated -> if (status.permissions.canUpdateBranch) {
            val methods = listOf(
                MenuItem("Update with merge commit", description = "The merge commit will be associated with your account.") {
                    model.updateBranch(status, PullRequestBranchUpdateMethod.MERGE)
                },
                MenuItem(
                    "Update with rebase",
                    description = "This pull request will be rebased on top of the latest changes and then force pushed.",
                ) {
                    model.updateBranch(status, PullRequestBranchUpdateMethod.REBASE)
                },
            )
            ActionMenu(methods, below) { open ->
                Button("Update branch", open, trailingIcon = Octicons.TriangleDown16, loading = "update" in running)
            }
        }
        MergeTopic.Queue -> status.queue?.let {
            Button("View merge queue", { navigator.openInBrowser(it.url) }, below, trailingIcon = Octicons.LinkExternal16)
        }
        else -> Unit
    }
}

/** What remains of the merge box after merging or closing: the branch and the way back. */
@Composable
private fun FinishedBox(pull: PullDetail, status: MergeStatus, model: MergeModel, modifier: Modifier) {
    val running by model.running.collectAsStateWithLifecycle()
    val head = status.head
    val isMerged = status.state == SubjectState.PullMerged
    var reverting by rememberSaveable { mutableStateOf(false) }
    val canDelete = head.refId != null && head.canDelete
    val canRestore = head.refId == null && head.repoId != null && head.canPush
    val canRevert = isMerged && status.permissions.canMerge
    BorderBox(modifier) {
        Row(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp)) {
            StateIcon(status.state, Modifier.padding(top = 2.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(
                    if (isMerged) "Pull request successfully merged and closed" else "Closed with unmerged commits",
                    style = PrimerTheme.typography.titleSmall,
                )
                Text(
                    finishedText(isMerged, head, canDelete),
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
                if (canDelete || canRestore || canRevert) {
                    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                        if (canDelete) Button("Delete branch", { model.deleteBranch(status) }, loading = "branch" in running)
                        if (canRestore) Button("Restore branch", { model.restoreBranch(status) }, loading = "branch" in running)
                        if (canRevert) Button("Revert", { reverting = true }, loading = "revert" in running)
                    }
                }
            }
        }
    }
    if (reverting) RevertSheet(pull, status, model, onDismiss = { reverting = false })
}

private fun finishedText(isMerged: Boolean, head: HeadBranch, canDelete: Boolean): String = when {
    head.refId == null -> "The branch ${head.name} has been deleted."
    isMerged && canDelete -> "You're all set — the branch ${head.name} can be safely deleted."
    isMerged -> "The changes are in the base branch now."
    else -> "This pull request is closed, but the branch ${head.name} has unmerged commits."
}
