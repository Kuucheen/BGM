package io.github.kuucheen.bettergithub.feature.copilot.tasks

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.Directory
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import io.github.kuucheen.bettergithub.feature.copilot.shared.quietly

internal class AgentTaskModel(private val repo: RepoId?, private val taskId: String, private val github: GitHubClient) : ScreenModel() {
    private val directory = Directory(github)

    val task: Loader<AgentTask> = freshLoader(::load)

    suspend fun poll(): Boolean {
        val fresh = quietly(::load) ?: return false
        task.update { fresh }
        return true
    }

    private suspend fun load(): AgentTask = github.needing(Requirement.ReadTask) {
        val response = get<TaskResponse>(if (repo == null) "/agents/tasks/$taskId" else "/agents/repos/$repo/tasks/$taskId")
        val task = directory.describe(listOf(response)).single().let { it.copy(repo = it.repo ?: repo) }
        if (task.pull != null || task.repo == null || task.branch == null) return@needing task
        // The pull request may have been opened after the agent was done, in which case the task only knows its branch.
        val pull = directory.pullOf(task.repo, task.branch)
        task.copy(pull = pull, baseBranch = pull?.base ?: task.baseBranch)
    }
}
