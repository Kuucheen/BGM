package io.github.kuucheen.bettergithub.feature.pulls.checks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.LoadContent

/** All checks of the last commit, grouped by the workflow or app that runs them. */
@Composable
fun ChecksTab(
    repo: RepoId,
    model: ChecksModel,
    headSha: String?,
    requiredChecks: Set<String>,
    canWrite: Boolean,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val awaitingApproval by model.awaitingApproval.state.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<Check?>(null) }
    LoadContent(model.checks) { reported ->
        val checks = remember(reported, requiredChecks) { reported.withExpected(requiredChecks) }
        val groups = remember(checks) { checks.grouped() }
        val approvals = awaitingApproval.valueOrNull.orEmpty()
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 16.dp + contentPadding.calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (canWrite && approvals.isNotEmpty()) item(key = "approval") { WorkflowApproval(model, approvals) }
            if (checks.isEmpty()) {
                item(key = "empty") {
                    Blankslate(
                        "No checks",
                        description = "Workflows and apps that test this pull request will show up here.",
                        icon = Octicons.Checklist24,
                    )
                }
            } else {
                item(key = "summary") { ChecksHeadline(checks) }
                items(groups, key = { it.key.toString() }) { group ->
                    CheckGroupBox(repo, group, model, canWrite, onDetails = { opened = it })
                }
            }
        }
    }
    opened?.let { CheckDetailsSheet(repo, it, model, canWrite, headSha, onDismiss = { opened = null }) }
}

@Composable
private fun ChecksHeadline(checks: List<Check>) {
    val summary = checks.summary() ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckIcon(summary.state, size = 24.dp)
        Column {
            Text(summary.title, style = PrimerTheme.typography.titleSmall)
            Text(summary.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

/** Asks to let the workflows of a first-time contributor run. */
@Composable
fun WorkflowApproval(model: ChecksModel, runIds: List<Long>, modifier: Modifier = Modifier) {
    val running by model.running.collectAsStateWithLifecycle()
    Banner(
        title = "${plural(runIds.size, "workflow")} awaiting approval",
        text = "This workflow requires approval from a maintainer.",
        modifier = modifier,
        variant = BannerVariant.Warning,
    ) {
        Button("Approve workflows to run", { model.approveWorkflows(runIds) }, size = ButtonSize.Small, loading = "approve" in running)
    }
}

@Composable
private fun CheckGroupBox(repo: RepoId, group: CheckGroup, model: ChecksModel, canWrite: Boolean, onDetails: (Check) -> Unit) {
    val navigator = LocalNavigator.current
    val runId = group.key.workflowRunId
    BorderBox(
        header = {
            if (group.key.logoUrl == null || runId != null) CheckIcon(group.state)
            else Avatar(group.key.logoUrl, null, size = 20.dp, square = true)
            Column(Modifier.weight(1f)) {
                Text(group.key.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                group.key.event?.let {
                    Text("on: $it", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
                }
            }
            val menu = groupMenu(repo, group, model, canWrite, onOpenRun = { navigator.navigate(it) })
            if (menu.isNotEmpty()) ActionMenu(menu) { open -> KebabButton(open) }
        },
    ) {
        group.checks.forEachIndexed { index, check ->
            if (index > 0) Divider()
            CheckRow(
                check,
                onClick = { check.jobRoute(repo)?.let(navigator::navigate) ?: onDetails(check) },
                onDetails = { onDetails(check) },
            )
        }
    }
}

private fun groupMenu(repo: RepoId, group: CheckGroup, model: ChecksModel, canWrite: Boolean, onOpenRun: (Route) -> Unit): List<MenuItem> {
    val runId = group.key.workflowRunId
    val hasFailed = group.checks.any { it.state == CheckState.Failure || it.state == CheckState.Cancelled }
    val isFinished = group.checks.none { it.isRunning }
    return listOfNotNull(
        runId?.let { MenuItem("View workflow run", Octicons.Workflow16) { onOpenRun(Route.WorkflowRun(repo, it)) } },
        MenuItem("Re-run failed checks", Octicons.Sync16) { model.rerunFailed(group) }
            .takeIf { canWrite && hasFailed && isFinished && group.key.suiteId != null },
        MenuItem("Re-run all checks", Octicons.Sync16) { model.rerunAll(group) }.takeIf { canWrite && isFinished && runId != null },
    )
}

/** Jobs of GitHub Actions have their own screen, everything else shows its details in a sheet. */
fun Check.jobRoute(repo: RepoId): Route? {
    val runId = group.workflowRunId ?: return null
    return checkRunId?.let { Route.Job(repo, runId, it) }
}

/** A check with its state, duration and whether it is required. [onDetails] opens its annotations. */
@Composable
fun CheckRow(check: Check, onClick: () -> Unit, modifier: Modifier = Modifier, onDetails: (() -> Unit)? = null) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        modifier = modifier,
        onClick = onClick,
        leading = { CheckIcon(check.state) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (check.annotations > 0 && onDetails != null) {
                    Button("${check.annotations}", onDetails, size = ButtonSize.Small, leadingIcon = Octicons.Alert16)
                }
                if (check.isRequired) Label("Required", variant = LabelVariant.Muted)
            }
        },
    ) {
        Text(check.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val status = check.statusText()
        if (status.isNotEmpty()) {
            Text(status, style = PrimerTheme.typography.caption, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** `Successful in 2m 10s — All tests passed`. */
private fun Check.statusText(): String {
    val time = duration()?.formatShort()
    val status = when (state) {
        CheckState.Success -> if (time != null) "Successful in $time" else null
        CheckState.Failure -> if (time != null) "Failing after $time" else null
        CheckState.Cancelled -> if (time != null) "Cancelled after $time" else "Cancelled"
        CheckState.Pending -> if (time != null) "In progress — started $time ago" else "In progress"
        CheckState.Queued -> "Queued".takeIf { description == null }
        CheckState.Skipped -> "Skipped"
        CheckState.Neutral -> if (time != null) "Completed in $time" else "Completed"
        CheckState.ActionRequired -> "Action required"
    }
    return listOfNotNull(status, description?.ifBlank { null }).joinToString(" — ")
}
