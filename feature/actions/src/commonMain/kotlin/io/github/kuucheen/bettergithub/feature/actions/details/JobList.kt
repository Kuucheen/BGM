package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.shared.RerunDialog
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberNow

private const val MANY_JOBS = 12

/** The jobs of a run. Long lists only show those groups open where something is going on or went wrong. */
fun LazyListScope.jobGroups(
    repo: RepoId,
    groups: List<JobGroup>,
    expansion: MutableMap<String, Boolean>,
    mayRerun: Boolean,
    model: RunModel,
) {
    val count = groups.sumOf { it.entries.size }
    item(key = "jobs") { SectionHeader("Jobs", count = count) }
    groups.forEach { group ->
        if (group.isSingle) {
            item(key = "job:${group.entries[0].job.id}") { JobRow(repo, group.entries[0], mayRerun, model) }
            return@forEach
        }
        val isOpen = expansion[group.title] ?: (count <= MANY_JOBS || group.state.isFailure)
        item(key = "group:${group.title}") { GroupRow(group, isOpen) { expansion[group.title] = !isOpen } }
        if (isOpen) {
            items(group.entries, key = { "job:${it.job.id}" }) { entry ->
                JobRow(repo, entry, mayRerun, model, Modifier.padding(start = 24.dp))
            }
        }
    }
}

@Composable
private fun GroupRow(group: JobGroup, isOpen: Boolean, onClick: () -> Unit) {
    ActionListItem(
        onClick = onClick,
        leading = { RunStateIcon(group.state) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                MutedCaption(
                    if (group.finished == group.entries.size) "${group.entries.size} jobs" else "${group.finished} of ${group.entries.size}",
                )
                Octicon(if (isOpen) Octicons.ChevronUp16 else Octicons.ChevronDown16, null, tint = PrimerTheme.colors.foreground.muted)
            }
        },
    ) {
        Text(group.title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    Divider()
}

@Composable
fun JobRow(repo: RepoId, entry: JobEntry, mayRerun: Boolean, model: RunModel, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val job = entry.job
    val now = rememberNow(job.state == RunState.InProgress)
    var asksRerun by remember { mutableStateOf(false) }
    Column(modifier) {
        ActionListItem(
            onClick = { navigator.navigate(Route.Job(repo, job.runId, job.id)) },
            onLongClick = if (mayRerun) { { asksRerun = true } } else null,
            leading = { RunStateIcon(job.state) },
            trailing = { MutedCaption(job.duration(now)?.formatShort() ?: job.state.title) },
        ) {
            Text(
                entry.label,
                style = PrimerTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            job.currentStep()?.let {
                Text(
                    it, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Divider()
    }
    if (asksRerun) {
        RerunDialog(
            "Re-run ${job.name}",
            "This starts a new attempt with this job and all jobs that depend on it.",
            onConfirm = { debug -> model.rerunJob(job, debug) { navigator.replace(Route.WorkflowRun(repo, job.runId)) } },
            onDismiss = { asksRerun = false },
        )
    }
}

/** How the jobs depend on each other, if they do. */
@Composable
fun JobGraphSection(repo: RepoId, run: WorkflowRun, jobs: List<Job>, model: RunModel) {
    val definitions by model.definitions.state.collectAsStateWithLifecycle()
    val nodes = remember(definitions, jobs, run.isActive) {
        definitions.valueOrNull?.takeIf { jobs.isNotEmpty() }?.let { buildJobGraph(it, jobs, run.isActive) }
    } ?: return
    val navigator = LocalNavigator.current
    var opened by remember { mutableStateOf<GraphNode?>(null) }
    BorderBox(Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) {
        JobGraphView(
            nodes,
            onOpen = { node ->
                val single = node.jobs.singleOrNull()
                if (single != null) navigator.navigate(Route.Job(repo, run.id, single.id)) else opened = node
            },
        )
    }
    opened?.let { node ->
        BottomSheet({ opened = null }, title = node.title) {
            node.jobs.forEach { JobRow(repo, JobEntry(it, it.name), mayRerun = false, model) }
        }
    }
}
