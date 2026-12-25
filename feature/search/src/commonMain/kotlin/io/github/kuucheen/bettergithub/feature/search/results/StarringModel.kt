package io.github.kuucheen.bettergithub.feature.search.results

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.search.graphql.StarMutation
import io.github.kuucheen.bettergithub.feature.search.graphql.UnstarMutation

/** For screens that list repositories which can be starred right there. */
abstract class StarringModel(protected val github: GitHubClient) : ScreenModel() {
    /** Puts [repository] in the place of the version with the same id, wherever it is shown. */
    protected abstract fun replace(repository: RepositoryResult)

    fun toggleStar(repository: RepositoryResult) {
        replace(repository.starred(!repository.isStarred))
        setStarred(repository.id, !repository.isStarred, onError = { replace(repository) })
    }

    protected fun setStarred(id: String, starred: Boolean, onError: () -> Unit) {
        action("star:$id", onError = { onError() }) {
            if (starred) github.mutate(StarMutation(id)) else github.mutate(UnstarMutation(id))
        }
    }
}

internal fun <T : SearchResult> List<T>.replacing(repository: RepositoryResult): List<T> =
    @Suppress("UNCHECKED_CAST") map { if (it is RepositoryResult && it.id == repository.id) repository as T else it }
