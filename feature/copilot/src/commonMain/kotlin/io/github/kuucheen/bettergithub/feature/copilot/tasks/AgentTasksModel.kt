package io.github.kuucheen.bettergithub.feature.copilot.tasks

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.Directory
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import io.github.kuucheen.bettergithub.feature.copilot.shared.poll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class TaskStateFilter(val title: String, val states: String?) {
    All("All states", null),
    Active("In progress", "queued,in_progress"),
    Waiting("Waiting for you or idle", "waiting_for_user,idle"),
    Completed("Completed", "completed"),
    Failed("Failed or cancelled", "failed,timed_out,cancelled"),
}

internal enum class TaskOrder(val title: String, val parameter: String) {
    Updated("Recently updated", "updated_at"),
    Created("Newest", "created_at"),
}

internal data class TaskFilter(
    val state: TaskStateFilter = TaskStateFilter.All,
    val order: TaskOrder = TaskOrder.Updated,
    val archived: Boolean = false,
    /** Only the user's own tasks. The list across all repositories never shows anything else. */
    val mine: Boolean = false,
)

internal class AgentTasksModel(
    private val repo: RepoId?,
    private val github: GitHubClient,
    private val accounts: AccountManager,
) : ScreenModel() {
    private val directory = Directory(github)

    /** Owner of the Spaces the menu leads to. */
    val login: String? get() = accounts.state.value.active?.login

    private val _filter = MutableStateFlow(TaskFilter())
    val filter: StateFlow<TaskFilter> = _filter.asStateFlow()

    val tasks: Pager<AgentTask> = pager(AgentTask::id, ::load)

    fun setFilter(filter: TaskFilter) {
        _filter.value = filter
        tasks.refresh(clear = true)
    }

    suspend fun poll(): Boolean {
        val filter = _filter.value
        return tasks.poll(AgentTask::id, wanted = { _filter.value == filter }) { load(null) }
    }

    private suspend fun load(cursor: String?): Page<AgentTask> = github.needing(Requirement.ReadTasks) {
        val filter = _filter.value
        val page = getPage<TaskResponse>(
            if (repo == null) "/agents/tasks" else "/agents/repos/$repo/tasks",
            cursor,
            "state" to filter.state.states,
            "sort" to filter.order.parameter,
            "is_archived" to true.takeIf { filter.archived },
            "creator_id" to accounts.state.value.active?.userId.takeIf { filter.mine },
            itemsKey = "tasks",
        )
        Page(directory.describe(page.items), page.nextCursor)
    }
}
