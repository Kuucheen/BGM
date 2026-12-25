package io.github.kuucheen.bettergithub.feature.actions.dispatch

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.shared.branchSearch
import io.github.kuucheen.bettergithub.feature.actions.workflow.DispatchInput
import io.github.kuucheen.bettergithub.feature.actions.workflow.InputType
import io.github.kuucheen.bettergithub.feature.actions.workflow.WorkflowFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Starts the workflow at [path] by hand. */
class DispatchModel(repo: RepoId, private val workflowId: Long, private val path: String, github: GitHubClient) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    private val _branch = MutableStateFlow<String?>(null)

    /** Null stands for the default branch. */
    val branch: StateFlow<String?> = _branch.asStateFlow()
    val branches = branchSearch(viewModelScope, repo, github)

    /** Every branch can have its own version of the file, and other inputs. */
    val file: Loader<WorkflowFile> = freshLoader { api.workflowFile(path, _branch.value) }

    val environments: Loader<List<String>> = freshLoader { api.environments() }

    private val _values = MutableStateFlow<Map<String, String>>(emptyMap())

    /** What the user entered. Inputs that are missing here have their default value. */
    val values: StateFlow<Map<String, String>> = _values.asStateFlow()

    fun chooseBranch(name: String) {
        _branch.value = name
        file.refresh()
    }

    fun enter(input: DispatchInput, value: String) {
        _values.value += input.name to value
    }

    fun start(inputs: List<DispatchInput>, defaultBranch: String, onStarted: (runId: Long?) -> Unit) = action {
        val runId = api.dispatch(workflowId, _branch.value ?: defaultBranch, inputValues(inputs, _values.value))
        _values.value = emptyMap()
        showMessage("Workflow run was requested")
        onStarted(runId)
    }
}

/** What to send for [inputs]. Empty optional values are left out, so that the workflow sees them as missing. */
fun inputValues(inputs: List<DispatchInput>, entered: Map<String, String>): Map<String, String> =
    inputs.associate { it.name to (entered[it.name] ?: it.default) }.filterValues { it.isNotEmpty() }

/** Explains what is wrong with [value], or returns null when it is fine. */
fun problem(input: DispatchInput, value: String): String? = when {
    input.required && value.isBlank() -> "This is required"
    input.type == InputType.Number && value.isNotBlank() && value.trim().toDoubleOrNull() == null -> "This has to be a number"
    else -> null
}
