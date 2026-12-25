package io.github.kuucheen.bettergithub.feature.actions.runs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoHeader
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.actions.api.RunFilter
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.dispatch.DispatchBanner
import io.github.kuucheen.bettergithub.feature.actions.shared.PollWhileVisible
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.add
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ActionsScreen(
    repo: RepoId,
    workflowId: Long?,
    model: ActionsModel = koinViewModel(key = "actions:$repo:$workflowId") { parametersOf(repo, workflowId) },
) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    val filter by model.filter.collectAsStateWithLifecycle()
    val workflows by model.workflows.state.collectAsStateWithLifecycle()
    val runs by model.runs.state.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<WorkflowRun?>(null) }
    val mayChange = header?.canWrite == true
    val workflow = filter.workflowId?.let { id -> workflows.valueOrNull.orEmpty().find { it.id == id } }
    ShowMessages(model)
    PollWhileVisible(runs.items.any { it.isActive }, interval = 10.seconds, refresh = model::poll)
    RepoScaffold(
        repo,
        RepoTab.Actions,
        menu = buildList {
            add(MenuItem("Caches", Octicons.Database16) { navigator.navigate(Route.ActionsCaches(repo)) })
            add(MenuItem("Deployments", Octicons.Rocket16) { navigator.navigate(Route.Deployments(repo)) })
            if (header?.canAdminister == true) {
                add(MenuItem("Runners", Octicons.Server16) { navigator.navigate(Route.ActionsRunners(repo)) })
                add(MenuItem("Actions settings", Octicons.Gear16) { navigator.navigate(Route.RepoSettings(repo, "actions")) })
            }
        },
    ) {
        if (workflows.valueOrNull?.isEmpty() == true && runs.isEmpty && !filter.isActive) {
            NoWorkflows(repo, header, model)
            return@RepoScaffold
        }
        PagedList(
            model.runs,
            key = WorkflowRun::id,
            header = {
                item(key = "workflow") { WorkflowHeader(repo, workflow, runs.totalCount, mayChange, model) }
                if (workflow != null && mayChange && workflow.isActive && workflow.hasFile) {
                    item(key = "dispatch") { DispatchBanner(repo, workflow, header?.defaultBranch, onStarted = model.runs::refresh) }
                }
                item(key = "filters") {
                    RunFilterBar(model, header?.defaultBranch)
                    Divider()
                }
            },
            empty = {
                if (filter.isActive) {
                    Blankslate("No workflow runs matched your search", icon = Octicons.Search24) {
                        Button("Clear filters", { model.show(RunFilter(filter.workflowId)) })
                    }
                } else {
                    Blankslate("There are no workflow runs yet", icon = Octicons.Workflow24)
                }
            },
        ) { run ->
            RunRow(
                run,
                showWorkflow = filter.workflowId == null,
                onClick = { navigator.navigate(Route.WorkflowRun(repo, run.id)) },
                onLongClick = { opened = run },
            )
        }
    }
    opened?.let { run -> RunSheet(repo, run, mayChange, model, onDismiss = { opened = null }) }
}

/** Shown for repositories that never used Actions, or where it is turned off. */
@Composable
private fun NoWorkflows(repo: RepoId, header: RepoHeader?, model: ActionsModel) {
    val navigator = LocalNavigator.current
    if (header?.canAdminister == true) {
        val isEnabled by model.isEnabled.state.collectAsStateWithLifecycle()
        if (isEnabled.valueOrNull == false) {
            Blankslate(
                "Actions is disabled",
                description = "GitHub Actions is turned off for this repository. You can allow it in the settings.",
                icon = Octicons.CircleSlash24,
            ) { Button("Open settings", { navigator.navigate(Route.RepoSettings(repo, "actions")) }) }
            return
        }
    }
    Blankslate(
        if (header?.canWrite == true) "Get started with GitHub Actions" else "No workflows yet",
        description = "Build, test, and deploy your code. Workflows are files in the folder .github/workflows.",
        icon = Octicons.Workflow24,
    ) {
        if (header?.canWrite == true) {
            val newFile = Route.EditFile(repo, null, ".github/workflows", isNew = true)
            Button("Create a workflow", { navigator.navigate(newFile) }, variant = ButtonVariant.Primary)
        }
    }
}
