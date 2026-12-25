package io.github.kuucheen.bettergithub.feature.actions.runs

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.RunCommand
import io.github.kuucheen.bettergithub.feature.actions.api.RunFilter
import io.github.kuucheen.bettergithub.feature.actions.api.Workflow
import io.github.kuucheen.bettergithub.feature.actions.api.WorkflowRun
import io.github.kuucheen.bettergithub.feature.actions.api.after
import io.github.kuucheen.bettergithub.feature.actions.shared.branchSearch
import io.github.kuucheen.bettergithub.feature.actions.shared.peopleSearch
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch

class ActionsModel(repo: RepoId, workflowId: Long?, github: GitHubClient) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    val workflows: Loader<List<Workflow>> = loader { api.workflows() }

    private val _filter = MutableStateFlow(RunFilter(workflowId))
    val filter: StateFlow<RunFilter> = _filter.asStateFlow()

    val runs: Pager<WorkflowRun> = pager({ it.id }) { cursor -> api.runs(_filter.value, cursor) }

    /** Whether Actions is turned on. Only administrators can load this. */
    val isEnabled: Loader<Boolean> = freshLoader { api.isEnabled() }

    val branches = branchSearch(viewModelScope, repo, github)
    val people = peopleSearch(viewModelScope, repo, github)

    fun show(filter: RunFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        runs.refresh(clear = true)
    }

    /** Looks for new runs and changes of known ones. Problems are not shown, because there will be a next time. */
    suspend fun poll(): Boolean {
        val filter = _filter.value
        return try {
            val latest = api.runs(filter, null).items
            if (filter == _filter.value) runs.update { shown -> if (shown.isEmpty()) shown else mergeRuns(shown, latest) }
            true
        } catch (_: GitHubException) {
            false
        }
    }

    fun setEnabled(workflow: Workflow, enabled: Boolean) {
        replace(workflow.copy(state = if (enabled) "active" else "disabled_manually"))
        action("workflow", onError = { replace(workflow) }) { api.setWorkflowEnabled(workflow.id, enabled) }
    }

    fun send(command: RunCommand, run: WorkflowRun, debug: Boolean) {
        val before = runs.state.value.items
        runs.update { shown ->
            if (command == RunCommand.Delete) shown.filter { it.id != run.id } else shown.map { if (it.id == run.id) it.after(
                command,
            ) else it }
        }
        action("run:${run.id}", onError = { runs.update { before } }) {
            api.send(command, run.id, debug)
            showMessage(command.done)
            delay(2.seconds)
            poll()
        }
    }

    private fun replace(workflow: Workflow) = workflows.update { all -> all.map { if (it.id == workflow.id) workflow else it } }
}
