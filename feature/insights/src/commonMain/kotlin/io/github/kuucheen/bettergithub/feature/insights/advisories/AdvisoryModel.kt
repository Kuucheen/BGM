package io.github.kuucheen.bettergithub.feature.insights.advisories

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.serialization.json.JsonElement

internal class AdvisoryModel(private val repo: RepoId, private val ghsaId: String, private val github: GitHubClient) : ScreenModel() {
    private val path = "/repos/$repo/security-advisories/$ghsaId"

    val advisory: Loader<Advisory> = loader { github.cachedGet<Advisory>(path) }

    val comments: Loader<List<AdvisoryComment>> = freshLoader {
        try {
            github.getPage<AdvisoryComment>("$path/comments", null, perPage = 100).items
        } catch (_: GitHubException.NotFound) {
            emptyList()
        }
    }

    /** Publishes, closes or accepts the advisory. */
    fun changeState(state: AdvisoryState) = action("state") {
        val changed = github.patch<Advisory>(path, jsonBody("state" to state.name.lowercase()))
        advisory.update { changed }
        showMessage("Advisory is now ${changed.state.title.lowercase()}")
    }

    fun requestCve() = action("cve") {
        github.post<JsonElement>("$path/cve")
        showMessage("CVE requested. GitHub reviews this within a few days.")
    }

    fun startFork() = action("fork") {
        github.post<JsonElement>("$path/forks")
        showMessage("GitHub is creating the private fork. This can take a few minutes.")
    }

    fun comment(text: String, onDone: () -> Unit) = action("comment") {
        val comment = github.post<AdvisoryComment>("$path/comments", jsonBody("body" to text))
        comments.update { it + comment }
        onDone()
    }
}
