package io.github.kuucheen.bettergithub.feature.actions.job

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.pinchToResizeCode
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.Step
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.duration
import io.github.kuucheen.bettergithub.feature.actions.details.MutedCaption
import io.github.kuucheen.bettergithub.feature.actions.log.LogHighlight
import io.github.kuucheen.bettergithub.feature.actions.log.LogMatch
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import io.github.kuucheen.bettergithub.feature.actions.shared.rememberNow

/** Number of entries above the first step. */
private const val HEADER_ITEMS = 1

/** The steps of a job with their output below them. */
@Composable
fun StepList(
    repo: RepoId,
    job: Job,
    run: WorkflowRun?,
    log: JobLog,
    search: LogSearchState?,
    model: JobModel,
    list: LazyListState,
    layout: LogLayout,
) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Pair<Step, Int>?>(null) }
    LazyColumn(Modifier.fillMaxSize().pinchToResizeCode(), list, contentPadding = PaddingValues(bottom = 48.dp)) {
        item(key = "header") {
            Column {
                JobHeader(repo, job, run)
                log.problem?.let { problem ->
                    Banner(
                        problem, Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), BannerVariant.Warning,
                        action = { Button("Try again", { model.loadLog(job) }) },
                    )
                }
                Divider()
            }
        }
        job.steps.forEachIndexed { position, step ->
            val isOpen = step.number in model.openSteps
            stickyHeader(key = "step:$position", contentType = "step") { StepRow(step, isOpen) { model.toggle(step) } }
            if (!isOpen) return@forEachIndexed
            val output = log.steps[step.number]
            if (output == null) {
                val isLoading = "log" in running || "step:${step.number}" in running
                item(key = "note:$position", contentType = "note") { StepNote(step, log, isLoading) }
            } else {
                val visible = output.visible
                items(visible.size, contentType = { "line" }) { index ->
                    val line = visible[index]
                    val highlight = search?.query?.ifEmpty { null }?.let { query ->
                        LogHighlight(query, search.match?.takeIf { it.step == step.number && it.line == line }?.start)
                    }
                    LogRow(output, line, layout, highlight, onLongClick = { selected = step to line })
                }
            }
        }
    }
    selected?.let { (step, line) ->
        val output = log.steps[step.number]
        val url = navigator.webUrl(Route.Job(repo, job.runId, job.id))
        if (output != null) LineSheet(output, step, line, url, onDismiss = { selected = null })
    }
}

/** Returns a function that opens whatever hides a line and scrolls there. */
@Composable
fun rememberReveal(model: JobModel, job: Job?, log: JobLog, list: LazyListState, layout: LogLayout): suspend (LogMatch) -> Unit {
    val density = LocalDensity.current
    return remember(model, job, log, list, layout.wrapLines) {
        { match ->
            val output = log.steps[match.step]
            if (job != null && output != null) {
                model.open(match.step)
                val position = output.reveal(match.line)
                val index = HEADER_ITEMS + position + job.steps.takeWhile { it.number != match.step }.sumOf { itemsOf(it, model, log) } + 1
                // The new lines have to be laid out before it is possible to scroll to them.
                withFrameNanos { }
                list.scrollToItem(index, -list.layoutInfo.viewportSize.height / 3)
                if (!layout.wrapLines) {
                    val start = with(density) { (layout.columnWidth * match.start).roundToPx() }
                    layout.scroll.scrollTo((start - list.layoutInfo.viewportSize.width / 2).coerceAtLeast(0))
                }
            }
        }
    }
}

private fun itemsOf(step: Step, model: JobModel, log: JobLog): Int =
    if (step.number in model.openSteps) 1 + (log.steps[step.number]?.visible?.size ?: 1) else 1

@Composable
private fun JobHeader(repo: RepoId, job: Job, run: WorkflowRun?) {
    val navigator = LocalNavigator.current
    val now = rememberNow(!job.state.isFinished)
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RunStateIcon(job.state, Modifier.padding(top = 3.dp), size = 20.dp)
            Column {
                Text(job.name, style = PrimerTheme.typography.titleMedium)
                val time = (if (job.state.isFinished) job.completedAt else job.startedAt)?.relativeTime(now)
                val duration = job.duration(now)?.formatShort()
                Text(
                    listOfNotNull(
                        job.state.verb, time, duration?.let { if (job.state.isFinished) "in $it" else "· $it" },
                    ).joinToString(" "),
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
        if (run != null) {
            Row(
                Modifier.clip(PrimerShape).clickable { navigator.navigate(Route.WorkflowRun(repo, run.id)) }.padding(vertical = 4.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                Octicon(Octicons.Workflow16, null, tint = PrimerTheme.colors.foreground.muted)
                Text(
                    run.title, Modifier.weight(1f, fill = false), color = PrimerTheme.colors.foreground.accent, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val runner = listOfNotNull(job.runnerName?.ifBlank { null }, job.labels.joinToString().ifEmpty { null }).distinct()
        if (runner.isNotEmpty()) IconText(runner.joinToString(" · "), Octicons.Server16)
        job.explanation()?.let { Banner(it) }
    }
}

/** Why there is nothing to see yet, or never will be. */
private fun Job.explanation(): String? = when (state) {
    RunState.Queued -> "Waiting for a runner to pick up this job. Requested labels: ${labels.joinToString().ifEmpty { "none" }}"
    RunState.Waiting -> "This job waits for a deployment to be approved. You can find it on the page of the run."
    RunState.Pending -> "This job waits for another run of the same concurrency group."
    RunState.InProgress -> "GitHub provides the output of a step as soon as the step is done."
    RunState.Skipped -> "This job was skipped."
    else -> if (steps.isEmpty()) "This job never started, so there are no logs." else null
}

@Composable
private fun StepRow(step: Step, isOpen: Boolean, onClick: () -> Unit) {
    val now = rememberNow(step.state == RunState.InProgress)
    val muted = PrimerTheme.colors.foreground.muted
    // Skipped steps and those to come have no output.
    val hasOutput = step.state != RunState.Skipped && (step.state.isFinished || step.state == RunState.InProgress)
    Column(Modifier.background(PrimerTheme.colors.background.default)) {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = hasOutput, onClick = onClick)
                .background(if (isOpen) PrimerTheme.colors.background.muted else Color.Transparent)
                .heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(10.dp),
            Alignment.CenterVertically,
        ) {
            val chevron = if (isOpen) Octicons.ChevronDown16 else Octicons.ChevronRight16
            Octicon(chevron, null, tint = if (hasOutput) muted else Color.Transparent)
            RunStateIcon(step.state)
            Text(
                step.name,
                Modifier.weight(1f),
                color = if (hasOutput) PrimerTheme.colors.foreground.default else muted,
                maxLines = if (isOpen) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            step.duration(now)?.let { MutedCaption(it.formatShort()) }
        }
        if (isOpen) Divider()
    }
}

@Composable
private fun StepNote(step: Step, log: JobLog, isLoading: Boolean) {
    Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
        when {
            isLoading -> Spinner(size = 24.dp)
            step.state == RunState.InProgress -> MutedCaption("The output appears here when the step is done.")
            else -> MutedCaption(log.problems[step.number] ?: log.problem ?: "This step has no output.")
        }
    }
}
