package io.github.kuucheen.bettergithub.feature.actions.runs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.RunFilter
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.commands
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.shared.RunCommandDialog
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import io.github.kuucheen.bettergithub.feature.actions.shared.icon
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberCopy
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberNow

@Composable
fun RunRow(run: WorkflowRun, showWorkflow: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    val now = rememberNow(run.isActive)
    ActionListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        leading = { RunStateIcon(run.state, Modifier.padding(top = 2.dp)) },
        verticalAlignment = Alignment.Top,
    ) {
        Text(run.title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(
            buildAnnotatedString {
                if (showWorkflow) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("${run.name.orEmpty()} ") }
                append("#${run.runNumber}: ${run.cause()}")
            },
            style = PrimerTheme.typography.bodySmall,
            color = muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            run.headBranch?.let { BranchName(it, Modifier.weight(1f, fill = false)) }
            IconText(run.createdAt.shortRelativeTime(now), Octicons.Calendar16)
            if (run.state == RunState.ActionRequired || (run.isActive && run.state != RunState.InProgress)) {
                Text(run.state.title, style = PrimerTheme.typography.caption, color = muted, maxLines = 1)
            } else {
                run.duration(now)?.let { IconText(it.formatShort(), Octicons.Stopwatch16) }
            }
        }
    }
}

/** Quick actions for a run in the list. */
@Composable
fun RunSheet(repo: RepoId, run: WorkflowRun, mayChange: Boolean, model: ActionsModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val filter by model.filter.collectAsStateWithLifecycle()
    var command by remember { mutableStateOf<RunCommand?>(null) }

    @Composable
    fun Entry(text: String, icon: ImageVector, description: String? = null, onClick: () -> Unit) = ActionListItem(
        text, description = description, icon = icon,
        onClick = {
            onDismiss()
            onClick()
        },
    )
    BottomSheet(onDismiss, title = "${run.name.orEmpty()} #${run.runNumber}") {
        if (mayChange) {
            run.commands().forEach { ActionListItem(it.title, icon = it.icon, danger = it.isDestructive, onClick = { command = it }) }
            Divider(Modifier.padding(vertical = 8.dp))
        }
        run.pullRequests.firstOrNull()?.let {
            Entry("View pull request", Octicons.GitPullRequest16, "#${it.number}") { navigator.navigate(Route.Pull(repo, it.number)) }
        }
        Entry("View commit", Octicons.GitCommit16, run.headSha.take(7)) { navigator.navigate(Route.Commit(repo, run.headSha)) }
        if (run.workflowId != filter.workflowId) {
            Entry("Show only this workflow", Octicons.Workflow16, run.name) { model.show(RunFilter(run.workflowId)) }
        }
        run.headBranch?.takeIf { it != filter.branch }?.let {
            Entry("Show only this branch", Octicons.GitBranch16, it) { model.show(filter.copy(branch = it)) }
        }
        run.actor?.takeIf { it.login != filter.actor }?.let {
            Entry("Show only runs of this person", Octicons.Person16, it.login) { model.show(filter.copy(actor = it.login)) }
        }
        navigator.webUrl(Route.WorkflowRun(repo, run.id))?.let { url ->
            Entry("Copy link", Octicons.Link16) { copy(url) }
            Entry("Share", Octicons.ShareAndroid16) { navigator.share(url) }
        }
    }
    command?.let {
        RunCommandDialog(
            it,
            onConfirm = { debug ->
                model.send(it, run, debug)
                onDismiss()
            },
            onDismiss = { command = null },
        )
    }
}
