package io.github.kuucheen.bettergithub.feature.profile.repos

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPrivacy
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.RepoItem
import io.github.kuucheen.bettergithub.feature.profile.graphql.RepositoriesQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.RepositoryOwnerQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.SearchRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.profile.setStarred
import io.github.kuucheen.bettergithub.feature.profile.toItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A language to filter by, with its color. */
data class LanguageOption(val name: String, val color: String?)

/** Facts about the owner of a repository list. */
data class RepoListOwner(val isOwn: Boolean, val canCreate: Boolean, val languages: List<LanguageOption>)

internal const val TYPING_DELAY = 300L

/** All repositories of a person or organization. */
class ReposModel(private val login: String, private val github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(RepoFilter())
    val filter: StateFlow<RepoFilter> = _filter.asStateFlow()

    val owner: Loader<RepoListOwner> = loader {
        github.cachedQuery(RepositoryOwnerQuery(login)).map { cached ->
            val data = cached.value.repositoryOwner ?: throw GitHubException.NotFound()
            Cached(data.toOwner(), cached.isFresh)
        }
    }

    val repositories: Pager<RepoItem> = pager(RepoItem::id) { cursor ->
        val filter = filter.value
        if (filter.needsSearch) search(filter, cursor) else list(filter, cursor)
    }

    init {
        viewModelScope.launch {
            filter.drop(1).debounce(TYPING_DELAY).collect { repositories.refresh(clear = true) }
        }
    }

    fun changeFilter(change: (RepoFilter) -> RepoFilter) = _filter.update(change)

    fun toggleStar(repo: RepoItem) {
        if (repo.id in running.value) return
        val starred = !repo.isStarred
        show(repo, starred)
        action(repo.id, onError = { show(repo, !starred) }) { github.setStarred(repo.id, starred) }
    }

    private fun show(repo: RepoItem, starred: Boolean) =
        repositories.update { items -> items.map { if (it.id == repo.id) it.withStar(starred) else it } }

    private suspend fun list(filter: RepoFilter, cursor: String?): Page<RepoItem> {
        val page = github.query(
            RepositoriesQuery(
                login = login,
                after = cursor,
                isFork = when (filter.type) {
                    RepoType.Sources -> false
                    RepoType.Forks -> true
                    else -> null
                },
                isArchived = true.takeIf { filter.type == RepoType.Archived },
                privacy = when (filter.type) {
                    RepoType.Public -> RepositoryPrivacy.PUBLIC
                    RepoType.Private -> RepositoryPrivacy.PRIVATE
                    else -> null
                },
                order = RepositoryOrder(filter.sort.direction, filter.sort.field),
            ),
        ).repositoryOwner?.repositories ?: throw GitHubException.NotFound()
        return Page(page.nodes.orEmpty().mapNotNull { it?.repoFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    private suspend fun search(filter: RepoFilter, cursor: String?): Page<RepoItem> {
        val page = github.query(SearchRepositoriesQuery(filter.searchQuery(login), cursor)).search
        return Page(page.nodes.orEmpty().mapNotNull { it?.repoFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.repositoryCount)
    }
}

private fun RepositoryOwnerQuery.RepositoryOwner.toOwner(): RepoListOwner {
    val languages = recent.nodes.orEmpty().map { it?.primaryLanguage?.let { language -> LanguageOption(language.name, language.color) } } +
        popular.nodes.orEmpty().map { it?.primaryLanguage?.let { language -> LanguageOption(language.name, language.color) } }
    return RepoListOwner(
        isOwn = onUser?.isViewer == true || onOrganization?.viewerIsAMember == true,
        canCreate = onUser?.isViewer == true || onOrganization?.viewerCanCreateRepositories == true,
        languages = languages.filterNotNull().distinctBy { it.name }.sortedBy { it.name.lowercase() },
    )
}
