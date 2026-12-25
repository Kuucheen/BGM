package io.github.kuucheen.bettergithub.feature.actions.runners

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.actions.api.ActionsApi
import io.github.kuucheen.bettergithub.feature.actions.api.Runner
import io.github.kuucheen.bettergithub.feature.actions.api.RunnerGroup

/** Machines that somebody runs for this repository. Only administrators can load them. */
class RunnersModel(repo: RepoId, github: GitHubClient) : ScreenModel() {
    private val api = ActionsApi(github, repo)

    val runners: Pager<Runner> = pager({ it.id }) { cursor -> api.runners(cursor) }

    /** Runners that the organization shares. Empty for people's own repositories, and for those who may not see them. */
    val groups: Loader<List<RunnerGroup>> = freshLoader {
        try {
            api.runnerGroups()
        } catch (_: GitHubException) {
            emptyList()
        }
    }

    fun remove(runner: Runner) {
        val before = runners.state.value.items
        runners.update { shown -> shown.filter { it.id != runner.id } }
        action("runner:${runner.id}", onError = { runners.update { before } }) {
            api.removeRunner(runner.id)
            showMessage("${runner.name} removed")
        }
    }
}
