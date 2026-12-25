package io.github.kuucheen.bettergithub.feature.actions.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.actions.api.Annotation
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.commands
import io.github.kuucheen.bettergithub.feature.actions.api.summary
import io.github.kuucheen.bettergithub.feature.actions.shared.PollWhileVisible
import io.github.kuucheen.bettergithub.feature.actions.shared.RunCommandDialog
import io.github.kuucheen.bettergithub.feature.actions.shared.icon
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.add
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun RunScreen(
    repo: RepoId,
    runId: Long,
    attempt: Int?,
    model: RunModel = koinViewModel(key = "run:$runId:$attempt") { parametersOf(repo, runId, attempt) },
) {
    val navigator = LocalNavigator.current
    val state by model.run.state.collectAsStateWithLifecycle()
    val run = state.valueOrNull
    val mayChange = rememberRepoHeader(repo)?.canWrite == true
    var command by remember { mutableStateOf<RunCommand?>(null) }
    var showUsage by remember { mutableStateOf(false) }
    ShowMessages(model)
    PollWhileVisible(run?.isActive == true, interval = 5.seconds, refresh = model::poll)
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = run?.let { "${it.name.orEmpty()} #${it.runNumber}" } ?: "Workflow run",
            subtitle = "$repo",
            onBack = navigator::back,
            actions = {
                if (run != null) {
                    ActionMenu(runMenu(repo, run, attempt, mayChange, model, { command = it }, { showUsage = true })) { KebabButton(it) }
                }
            },
        )
        val current = state
        if (current is LoadState.Loaded) {
            // Pulling down is about everything on the page.
            Refreshable(current.refreshing, model::refresh) {
                RunContent(repo, current.value, attempt, mayChange, model, onCommand = { command = it })
            }
        } else {
            LoadContent(model.run, placeholder = { SkeletonList(avatar = false) }) {}
        }
    }
    command?.let {
        RunCommandDialog(
            it,
            onConfirm = { debug ->
                model.send(it, debug) {
                    if (it == RunCommand.Delete) navigator.back() else navigator.replace(Route.WorkflowRun(repo, runId))
                }
            },
            onDismiss = { command = null },
        )
    }
    if (showUsage) UsageSheet(model, onDismiss = { showUsage = false })
}

@Composable
private fun runMenu(
    repo: RepoId,
    run: WorkflowRun,
    attempt: Int?,
    mayChange: Boolean,
    model: RunModel,
    onCommand: (RunCommand) -> Unit,
    onUsage: () -> Unit,
): List<MenuItem> {
    val navigator = LocalNavigator.current
    val url = navigator.webUrl(Route.WorkflowRun(repo, run.id, attempt))
    return buildList {
        if (run.workflowPath.startsWith(".github/")) {
            add(MenuItem("View workflow file", Octicons.FileCode16) { navigator.navigate(Route.File(repo, run.headSha, run.workflowPath)) })
        }
        add(MenuItem("All runs of this workflow", Octicons.Workflow16) { navigator.navigate(Route.Actions(repo, run.workflowId)) })
        add(MenuItem("Usage", Octicons.Meter16, onClick = onUsage))
        if (!run.isActive) add(MenuItem("Download log archive", Octicons.Download16) { model.downloadLogs(run) })
        if (mayChange) {
            run.commands().forEachIndexed { index, command ->
                add(MenuItem(command.title, command.icon, danger = command.isDestructive, startsGroup = index == 0) { onCommand(command) })
            }
        }
        if (url != null) {
            add(MenuItem("Share", Octicons.ShareAndroid16, startsGroup = true) { navigator.share(url) })
            add(
                MenuItem("Open in browser", Octicons.LinkExternal16, description = "Job summaries are only on github.com") {
                    navigator.openInBrowser(url)
                },
            )
        }
    }
}

@Composable
private fun RunContent(
    repo: RepoId,
    run: WorkflowRun,
    attempt: Int?,
    mayChange: Boolean,
    model: RunModel,
    onCommand: (RunCommand) -> Unit,
) {
    val jobs by model.jobs.state.collectAsStateWithLifecycle()
    val artifacts by model.artifacts.state.collectAsStateWithLifecycle()
    val annotations by model.annotations.state.collectAsStateWithLifecycle()
    val reviews by model.reviews.state.collectAsStateWithLifecycle()
    val allJobs = jobs.valueOrNull.orEmpty()
    val groups = remember(allJobs) { groupJobs(allJobs) }
    val expansion = remember { mutableStateMapOf<String, Boolean>() }
    val ownAnnotations = remember(annotations, allJobs) {
        val ids = allJobs.map { it.id }.toSet()
        annotations.valueOrNull.orEmpty().filter { it.jobId in ids }.sortedBy { it.level }
    }
    var allAnnotations by remember { mutableStateOf(false) }
    val navigator = LocalNavigator.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "header") { RunHeader(repo, run, attempt) }
        item(key = "facts") { RunFacts(run, allJobs, artifacts.valueOrNull?.size) }
        if (mayChange) item(key = "commands") { MainCommands(run, onCommand) }
        if (run.state == RunState.ActionRequired) item(key = "approval") { ApprovalNotice(mayChange, onCommand) }
        if (run.state == RunState.Waiting) item(key = "deployments") { PendingDeployments(model) }
        item(key = "graph") { JobGraphSection(repo, run, allJobs, model) }
        when (val state = jobs) {
            LoadState.Loading -> item(key = "jobs") { SkeletonList(rows = 4, avatar = false) }
            is LoadState.Failed -> item(key = "jobs") { ErrorState(state.error, model.jobs::refresh) }
            is LoadState.Loaded -> if (allJobs.isEmpty()) {
                item(key = "jobs") { NoJobs(repo, run) }
            } else {
                jobGroups(repo, groups, expansion, mayChange && run.canRerun(), model)
            }
        }
        if (ownAnnotations.isNotEmpty()) {
            item(key = "annotations") { SectionHeader("Annotations") { MutedCaption(ownAnnotations.summary()) } }
            val shown = if (allAnnotations) ownAnnotations else ownAnnotations.take(COLLAPSED_ANNOTATIONS)
            items(shown) { annotation ->
                AnnotationRow(annotation) { navigator.navigate(annotation.route(repo, run)) }
                Divider()
            }
            if (shown.size < ownAnnotations.size) {
                item(key = "all annotations") {
                    ActionListItem(
                        "Show all ${ownAnnotations.size} annotations", icon = Octicons.ChevronDown16, onClick = { allAnnotations = true },
                    )
                }
            }
        }
        artifacts.valueOrNull?.takeIf { it.isNotEmpty() }?.let { all ->
            item(key = "artifacts") { SectionHeader("Artifacts", count = all.size) }
            items(all, key = { "artifact:${it.id}" }) { artifact ->
                ArtifactRow(artifact, mayChange, model)
                Divider()
            }
        }
        reviews.valueOrNull?.takeIf { it.isNotEmpty() }?.let { all ->
            item(key = "reviews") { SectionHeader("Deployment reviews") }
            items(all) { ReviewRow(it) }
        }
    }
}

private const val COLLAPSED_ANNOTATIONS = 10

private fun Annotation.route(repo: RepoId, run: WorkflowRun): Route = when {
    path != null -> Route.File(repo, run.headSha, path, firstLine.coerceAtLeast(1), lastLine.takeIf { it > firstLine })
    jobId != null -> Route.Job(repo, run.id, jobId)
    else -> Route.WorkflowRun(repo, run.id)
}

@Composable
private fun NoJobs(repo: RepoId, run: WorkflowRun) {
    val navigator = LocalNavigator.current
    if (run.state.isFailure) {
        Banner(
            "This run likely failed because of a workflow file issue.",
            Modifier.padding(16.dp),
            BannerVariant.Critical,
            action = { Button("View workflow file", { navigator.navigate(Route.File(repo, run.headSha, run.workflowPath)) }) },
        )
    } else if (run.state != RunState.ActionRequired) {
        Blankslate("No jobs yet", description = "They appear here as soon as GitHub starts them.", icon = Octicons.Workflow24)
    }
}

/** The one thing people most likely came for. Everything else is in the menu. */
@Composable
private fun MainCommands(run: WorkflowRun, onCommand: (RunCommand) -> Unit) {
    val shown = run.commands().filter { it.isRerun || it == RunCommand.Cancel }.sortedByDescending { it == RunCommand.RerunFailed }
    if (shown.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        shown.forEach { command -> Button(command.title, { onCommand(command) }, Modifier.weight(1f), leadingIcon = command.icon) }
    }
}

@Composable
private fun ApprovalNotice(mayApprove: Boolean, onCommand: (RunCommand) -> Unit) {
    Banner(
        if (mayApprove) {
            "This workflow needs your approval, because it comes from somebody who hasn't contributed before."
        } else {
            "This workflow requires approval from a maintainer."
        },
        Modifier.padding(horizontal = 16.dp).padding(top = 16.dp),
        BannerVariant.Warning,
        action = if (mayApprove) { { Button(RunCommand.Approve.title, { onCommand(RunCommand.Approve) }) } } else null,
    )
}
