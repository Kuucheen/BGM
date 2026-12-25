package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.UserLink
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.runs.eventTitle
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import io.github.kuucheen.bettergithub.feature.actions.shared.color
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberNow

@Composable
fun MutedCaption(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
}

/** Title, who and what started the run, and the switch between attempts. */
@Composable
fun RunHeader(repo: RepoId, run: WorkflowRun, attempt: Int?) {
    val navigator = LocalNavigator.current
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RunStateIcon(run.state, Modifier.padding(top = 5.dp), size = 20.dp)
            Text(run.title, style = PrimerTheme.typography.titleLarge)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val line = Modifier.align(Alignment.CenterVertically)
            val cause = if (run.runAttempt > 1) "re-ran" else "triggered via ${eventTitle(run.event).lowercase()}"
            val actor = if (run.runAttempt > 1) run.triggeringActor ?: run.actor else run.actor
            actor?.let { UserLink(it.login, it.avatarUrl, line) }
            Text(
                "$cause ${run.startedAt.relativeTime()}",
                line,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val line = Modifier.align(Alignment.CenterVertically)
            run.pullRequests.firstOrNull()?.let { pull ->
                LinkText("#${pull.number}", { navigator.navigate(Route.Pull(repo, pull.number)) }, line)
            }
            Row(
                line.clickable { navigator.navigate(Route.Commit(repo, run.headSha)) },
                Arrangement.spacedBy(4.dp),
                Alignment.CenterVertically,
            ) {
                Octicon(Octicons.GitCommit16, "Commit", tint = PrimerTheme.colors.foreground.muted)
                Text(run.headSha.take(7), style = PrimerTheme.typography.codeInline)
            }
            run.headBranch?.let { branch ->
                val source = run.headRepository?.takeIf { !it.fullName.equals("$repo", ignoreCase = true) }
                val home = source?.let { RepoId(it.owner.login, it.name) } ?: repo
                val label = if (source == null) branch else "${source.owner.login}:$branch"
                BranchName(label, line) { navigator.navigate(Route.Tree(home, branch)) }
            }
        }
        if (run.runAttempt > 1 || attempt != null) AttemptSwitch(repo, run, attempt)
    }
}

@Composable
private fun AttemptSwitch(repo: RepoId, run: WorkflowRun, attempt: Int?) {
    val navigator = LocalNavigator.current
    // Seen from an old attempt it isn't known how many there are, so the way forward is to the latest one.
    val items = (run.runAttempt downTo 1).map { number ->
        MenuItem("Attempt #$number", Octicons.History16, selected = number == run.runAttempt) {
            if (number != run.runAttempt) navigator.replace(Route.WorkflowRun(repo, run.id, number))
        }
    }
    val latest = MenuItem("Latest attempt", Octicons.Sync16) { navigator.replace(Route.WorkflowRun(repo, run.id)) }
    ActionMenu(if (attempt == null) items else listOf(latest) + items) { open ->
        Button(
            if (attempt == null) "Latest attempt #${run.runAttempt}" else "Attempt #$attempt",
            open,
            size = ButtonSize.Small,
            leadingIcon = Octicons.History16,
            trailingIcon = Octicons.TriangleDown16,
        )
    }
}

@Composable
fun RunFacts(run: WorkflowRun, jobs: List<Job>, artifacts: Int?) {
    val now = rememberNow(run.isActive)
    val lastJob = jobs.mapNotNull { it.completedAt }.maxOrNull()?.takeIf { !run.isActive && it > run.startedAt }
    val duration = if (lastJob != null) lastJob - run.startedAt else run.duration(now).takeIf { run.state != RunState.Queued }
    BorderBox(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Fact("Status", run.state.title, run.state.color())
            Fact("Total duration", duration?.formatShort() ?: "–")
            Fact("Artifacts", artifacts?.takeIf { it > 0 }?.toString() ?: "–")
        }
    }
}

@Composable
private fun RowScope.Fact(label: String, value: String, color: Color = PrimerTheme.colors.foreground.default) {
    Column(Modifier.weight(1f).padding(horizontal = 12.dp), Arrangement.spacedBy(2.dp)) {
        MutedCaption(label)
        Text(value, style = PrimerTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
