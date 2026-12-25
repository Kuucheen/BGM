package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.feature.home.graphql.RepositoryByNameQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.RepositoryDetailsQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.fragment.RepositoryInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Immutable
data class RepoDetails(val id: String, val isStarred: Boolean, val summary: RepoSummary)

fun RepositoryInfo.toDetails() = RepoDetails(
    id = id,
    isStarred = viewerHasStarred,
    summary = RepoSummary(
        repo = RepoId(owner.login, name),
        description = description,
        isPrivate = isPrivate,
        isFork = isFork,
        isArchived = isArchived,
        language = primaryLanguage?.name,
        languageColor = primaryLanguage?.color,
        stars = stargazerCount,
        forks = forkCount,
        updatedAt = pushedAt,
        ownerAvatarUrl = owner.avatarUrl,
    ),
)

/** Names of repositories are not case sensitive, so they are compared by this key. */
val RepoId.key: String get() = toString().lowercase()

/** Descriptions, stars and so on of repositories that favorites and events only know the name of. */
internal class RepoDetailsStore(private val github: GitHubClient) {
    private val _details = MutableStateFlow<Map<String, RepoDetails>>(emptyMap())
    private val requested = mutableSetOf<String>()

    /** By [RepoId.key]. */
    val details: StateFlow<Map<String, RepoDetails>> = _details.asStateFlow()

    /** Loads those of [repos] that aren't known yet, or all of them when [again] is set. Failures are ignored, names are enough. */
    suspend fun load(repos: Collection<RepoId>, again: Boolean = false) {
        val keys = repos.map { it.key }.distinct().filter { again || it !in requested }
        requested += keys
        // Sorted, so that the same repositories always lead to the same cached response.
        for (names in keys.sorted().chunked(MAX_PER_REQUEST)) {
            try {
                github.cachedQuery(RepositoryDetailsQuery(searchFor(names))).collect { response ->
                    val found = response.value.search.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toDetails() }
                    _details.update { known -> known + found.associateBy { it.summary.repo.key } }
                }
                names.filter { it !in _details.value }.take(MAX_RENAMED).forEach { loadRenamed(it) }
            } catch (_: GitHubException) {
                requested -= names.toSet()
            }
        }
    }

    private suspend fun loadRenamed(name: String) {
        val repo = RepoId.parse(name) ?: return
        try {
            github.cachedQuery(RepositoryByNameQuery(repo.owner, repo.name)).collect { response ->
                response.value.repository?.repositoryInfo?.toDetails()?.let { found -> _details.update { it + (name to found) } }
            }
        } catch (_: GitHubException.NotFound) {
            // Deleted or private by now.
        }
    }

    fun change(id: String, change: (RepoDetails) -> RepoDetails) =
        _details.update { known -> known.mapValues { (_, details) -> if (details.id == id) change(details) else details } }

    private companion object {
        const val MAX_PER_REQUEST = 100
        const val MAX_RENAMED = 5
    }
}

internal fun searchFor(names: List<String>): String = names.joinToString(" ") { "repo:$it" } + " fork:true"
