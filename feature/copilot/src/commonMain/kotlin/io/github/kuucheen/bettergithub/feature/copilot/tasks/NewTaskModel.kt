package io.github.kuucheen.bettergithub.feature.copilot.tasks

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.graphql.AgentSetupQuery
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** Where a new task begins. With [headBranch] the agent continues on that branch instead of making a new one. */
@Immutable
internal data class TaskStart(val repo: RepoId? = null, val baseBranch: String? = null, val headBranch: String? = null)

/** The models GitHub documents for tasks started by apps. There is no way to ask which of them a plan includes. */
internal val AGENT_MODELS = listOf(
    "claude-opus-4.6" to "Claude Opus 4.6",
    "claude-sonnet-4.6" to "Claude Sonnet 4.6",
    "claude-opus-4.5" to "Claude Opus 4.5",
    "claude-sonnet-4.5" to "Claude Sonnet 4.5",
    "gpt-5.4" to "GPT-5.4",
    "gpt-5.3-codex" to "GPT-5.3-Codex",
    "gpt-5.2-codex" to "GPT-5.2-Codex",
)

@Immutable
internal data class NewTask(
    val prompt: String = "",
    val repo: RepoId? = null,
    /** Null stands for the default branch. */
    val baseBranch: String? = null,
    val headBranch: String? = null,
    val customAgent: String? = null,
    /** Null leaves the choice to GitHub. */
    val model: String? = null,
    val createPull: Boolean = true,
) {
    val canStart: Boolean get() = repo != null && prompt.isNotBlank()

    fun body(): JsonObject = jsonBody(
        "prompt" to prompt.trim(),
        "base_ref" to baseBranch,
        "head_ref" to headBranch,
        "custom_agent" to customAgent,
        "model" to model,
        // An existing branch usually has its pull request already.
        "create_pull_request" to createPull.takeIf { headBranch == null },
    )
}

/** What a repository offers for tasks. [hasCopilot] is null when GitHub didn't say. */
@Immutable
internal data class AgentSetup(val defaultBranch: String?, val customAgents: List<String>, val hasCopilot: Boolean?)

@Serializable
private data class StartedTask(val id: String)

internal class NewTaskModel(private val start: TaskStart, private val github: GitHubClient, private val drafts: DraftStore) : ScreenModel() {
    private val draftKey = "agent-task:${start.repo ?: ""}:${start.headBranch ?: ""}"

    private val _task = MutableStateFlow(NewTask(drafts.get(draftKey), start.repo, start.baseBranch, start.headBranch))
    val task: StateFlow<NewTask> = _task.asStateFlow()

    /** Null while loading. */
    val setup: StateFlow<AgentSetup?> = _task.map { it.repo }.distinctUntilChanged()
        .transformLatest { repo ->
            emit(null)
            if (repo != null) emit(loadSetup(repo))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun change(change: (NewTask) -> NewTask) {
        _task.update(change)
        drafts.set(draftKey, _task.value.prompt)
    }

    /** Branches and agents belong to one repository, so choosing another one resets them. */
    fun selectRepository(repo: RepoId) = change { if (it.repo == repo) it else it.copy(repo = repo, baseBranch = null, customAgent = null) }

    fun start(onStarted: (Route.AgentTask) -> Unit) = action(START) {
        val task = _task.value
        val repo = task.repo ?: return@action
        val started = github.needing(Requirement.StartTasks) { post<StartedTask>("/agents/repos/$repo/tasks", task.body()) }
        drafts.clear(draftKey)
        _task.value = NewTask(repo = start.repo, baseBranch = start.baseBranch, headBranch = start.headBranch)
        onStarted(Route.AgentTask(repo, started.id))
    }

    private suspend fun loadSetup(repo: RepoId): AgentSetup = try {
        val repository = github.query(AgentSetupQuery(repo.owner, repo.name)).repository ?: throw GitHubException.NotFound()
        AgentSetup(
            defaultBranch = repository.defaultBranchRef?.name,
            customAgents = repository.agents?.onTree?.entries.orEmpty().mapNotNull { customAgentId(it.name) },
            hasCopilot = repository.suggestedActors.nodes?.any { it?.login?.startsWith("copilot", ignoreCase = true) == true },
        )
    } catch (e: GitHubException) {
        showMessage(e.message)
        AgentSetup(null, emptyList(), null)
    }

    companion object {
        const val START = "start"
    }
}

/** `.github/agents/reviewer.agent.md` is called `reviewer`. Null for files that don't describe an agent. */
internal fun customAgentId(fileName: String): String? {
    if (!fileName.endsWith(".md") || fileName.equals("README.md", ignoreCase = true)) return null
    return fileName.removeSuffix(".md").removeSuffix(".agent").ifEmpty { null }
}
