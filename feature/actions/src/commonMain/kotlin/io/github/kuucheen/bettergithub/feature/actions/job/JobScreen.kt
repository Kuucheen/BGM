package io.github.kuucheen.bettergithub.feature.actions.job

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.actions.api.Job
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.details.MutedCaption
import io.github.kuucheen.bettergithub.feature.actions.log.LogMatch
import io.github.kuucheen.bettergithub.feature.actions.log.MAX_MATCHES
import io.github.kuucheen.bettergithub.feature.actions.shared.PollWhileVisible
import io.github.kuucheen.bettergithub.feature.actions.shared.RerunDialog
import io.github.kuucheen.bettergithub.feature.actions.workflow.text
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun JobScreen(
    repo: RepoId,
    runId: Long,
    jobId: Long,
    model: JobModel = koinViewModel(key = "job:$jobId") { parametersOf(repo, runId, jobId) },
) {
    val navigator = LocalNavigator.current
    val state by model.job.state.collectAsStateWithLifecycle()
    val run by model.run.state.collectAsStateWithLifecycle()
    val log by model.log.collectAsStateWithLifecycle()
    val search by model.search.collectAsStateWithLifecycle()
    val job = state.valueOrNull
    val mayChange = rememberRepoHeader(repo)?.canWrite == true
    var asksRerun by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val layout = rememberLogLayout(model, log)
    ShowMessages(model)
    PollWhileVisible(job?.state?.isFinished == false, interval = 4.seconds, refresh = model::poll)
    LaunchedEffect(job?.state) { if (job != null && job.state.isFinished && job.steps.isNotEmpty()) model.loadLog(job) }
    val reveal = rememberReveal(model, job, log, list, layout)
    // People open failed jobs to see what went wrong.
    var wentToError by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(log.text) {
        val failed = job?.steps?.firstOrNull { it.state.isFailure } ?: return@LaunchedEffect
        val error = log.steps[failed.number]?.firstError
        if (error != null && !wentToError) reveal(LogMatch(failed.number, error, 0))
        if (log.text != null) wentToError = true
    }
    LaunchedEffect(search?.match) { search?.match?.let { reveal(it) } }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = job?.name ?: "Job",
            subtitle = run.valueOrNull?.let { "${it.name.orEmpty()} #${it.runNumber}" } ?: "$repo",
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.WorkflowRun(repo, runId)) },
            actions = {
                if (log.steps.isNotEmpty()) {
                    IconButton(Octicons.Search16, "Search logs", { if (search == null) model.search("") else model.stopSearch() })
                }
                if (job != null) {
                    val goToError = log.firstError?.let { (step, line) -> { scope.launch { reveal(LogMatch(step, line, 0)) }; Unit } }
                    val rerun = if (mayChange && run.valueOrNull?.canRerun() == true) { { asksRerun = true } } else null
                    ActionMenu(jobMenu(repo, job, run.valueOrNull, log, layout, model, goToError, rerun)) { KebabButton(it) }
                }
            },
        )
        search?.let { SearchBar(it, model) }
        LoadContent(model.job, placeholder = { SkeletonList(avatar = false) }) { loaded -> StepList(repo, loaded, run.valueOrNull, log, search, model, list, layout) }
    }
    if (asksRerun && job != null) {
        RerunDialog(
            "Re-run ${job.name}",
            "This starts a new attempt with this job and all jobs that depend on it.",
            onConfirm = { debug -> model.rerun(debug) { navigator.replace(Route.WorkflowRun(repo, runId)) } },
            onDismiss = { asksRerun = false },
        )
    }
}

@Composable
private fun jobMenu(
    repo: RepoId,
    job: Job,
    run: WorkflowRun?,
    log: JobLog,
    layout: LogLayout,
    model: JobModel,
    goToError: (() -> Unit)?,
    rerun: (() -> Unit)?,
): List<MenuItem> {
    val navigator = LocalNavigator.current
    val url = navigator.webUrl(Route.Job(repo, job.runId, job.id))
    return buildList {
        if (goToError != null) add(MenuItem("Go to first error", Octicons.XCircle16, onClick = goToError))
        add(MenuItem("Wrap lines", Octicons.Wrap16, selected = layout.wrapLines) { model.wrapLines.set(!layout.wrapLines) })
        add(
            MenuItem("Show timestamps", Octicons.Clock16, description = "In UTC", selected = layout.showTimestamps) {
                model.showTimestamps.set(!layout.showTimestamps)
            },
        )
        if (log.text != null) add(MenuItem("Download log", Octicons.Download16) { model.download(job) })
        if (rerun != null) add(MenuItem("Re-run job", Octicons.Sync16, startsGroup = true, onClick = rerun))
        if (run != null && run.workflowPath.startsWith(".github/")) {
            add(
                MenuItem("View workflow file", Octicons.FileCode16, startsGroup = rerun == null) {
                    navigator.navigate(Route.File(repo, run.headSha, run.workflowPath))
                },
            )
        }
        if (url != null) {
            add(MenuItem("Share", Octicons.ShareAndroid16, startsGroup = true) { navigator.share(url) })
            add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) })
        }
    }
}

@Composable
private fun SearchBar(state: LogSearchState, model: JobModel) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val matches = state.matches
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchInput(state.query, model::search, Modifier.weight(1f).focusRequester(focus), "Search logs", onSearch = { model.moveSearch(1) })
        MutedCaption(
            when {
                state.query.isEmpty() -> ""
                matches == null -> "…"
                matches.isEmpty() -> "0/0"
                else -> "${state.current + 1}/${matches.size}${if (matches.size == MAX_MATCHES) "+" else ""}"
            },
            Modifier.padding(start = 8.dp),
        )
        val canMove = !matches.isNullOrEmpty()
        IconButton(Octicons.ChevronUp16, "Previous match", { model.moveSearch(-1) }, enabled = canMove)
        IconButton(Octicons.ChevronDown16, "Next match", { model.moveSearch(1) }, enabled = canMove)
        IconButton(Octicons.X16, "Close search", model::stopSearch)
    }
    Divider()
}
