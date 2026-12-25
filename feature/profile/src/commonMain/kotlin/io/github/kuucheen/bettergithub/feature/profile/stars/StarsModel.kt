package io.github.kuucheen.bettergithub.feature.profile.stars

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.LoadProgress
import io.github.kuucheen.bettergithub.feature.profile.LocalList
import io.github.kuucheen.bettergithub.feature.profile.RepoItem
import io.github.kuucheen.bettergithub.feature.profile.graphql.StarListRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.StarredRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.profile.repos.LanguageOption
import io.github.kuucheen.bettergithub.feature.profile.repos.TYPING_DELAY
import io.github.kuucheen.bettergithub.feature.profile.setStarred
import io.github.kuucheen.bettergithub.feature.profile.toItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where a list of starred repositories comes from: everything a person starred, or one of their lists. */
sealed interface StarSource {
    data class All(val login: String) : StarSource
    data class OneList(val id: String) : StarSource
}

enum class StarSort(val title: String, val order: Comparator<RepoItem>?) {
    /** The order GitHub returns, the only one that doesn't need the whole list. */
    Added("Recently starred", null),
    Active("Recently active", compareByDescending { it.summary.updatedAt }),
    Stars("Most stars", compareByDescending { it.summary.stars }),
}

@Immutable
data class StarFilter(val query: String = "", val language: String? = null, val sort: StarSort = StarSort.Added) {
    val isActive: Boolean get() = query.isNotBlank() || language != null

    fun matches(repo: RepoItem): Boolean {
        val words = query.trim()
        val summary = repo.summary
        return (language == null || summary.language == language) &&
            (words.isEmpty() || "${summary.repo}".contains(words, ignoreCase = true) || summary.description.orEmpty().contains(words, ignoreCase = true))
    }
}

/** Starred repositories. GitHub can't search them, so this happens on the device. */
class StarredReposModel(private val source: StarSource, private val github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(StarFilter())
    val filter: StateFlow<StarFilter> = _filter.asStateFlow()

    private val stars = LocalList(::load)
    val progress: StateFlow<LoadProgress> = stars.progress

    /** Languages of everything loaded so far. */
    private val _languages = MutableStateFlow<List<LanguageOption>>(emptyList())
    val languages: StateFlow<List<LanguageOption>> = _languages.asStateFlow()

    val repositories: Pager<RepoItem> = pager(RepoItem::id) { cursor ->
        val filter = filter.value
        stars.page(cursor, filter.sort.order, filter::matches)
    }

    init {
        viewModelScope.launch {
            filter.drop(1).debounce(TYPING_DELAY).collect {
                stars.keepLoaded()
                repositories.refresh(clear = true)
            }
        }
    }

    fun changeFilter(change: (StarFilter) -> StarFilter) = _filter.update(change)

    fun toggleStar(repo: RepoItem) {
        val starred = !repo.isStarred
        show(repo, starred)
        action(repo.id, onError = { show(repo, !starred) }) { github.setStarred(repo.id, starred) }
    }

    fun removeFromList(repo: RepoItem) {
        stars.remove { it.id == repo.id }
        repositories.update { items -> items.filter { it.id != repo.id } }
    }

    private fun show(repo: RepoItem, starred: Boolean) {
        val change = { item: RepoItem -> if (item.id == repo.id) item.withStar(starred) else item }
        stars.update(change)
        repositories.update { it.map(change) }
    }

    private suspend fun load(cursor: String?): Page<RepoItem> {
        val size = LocalList.sizeOfPage(cursor)
        val page = when (source) {
            is StarSource.All -> github.query(StarredRepositoriesQuery(source.login, size, cursor)).toPage()
            is StarSource.OneList -> github.query(StarListRepositoriesQuery(source.id, size, cursor)).toPage()
        }
        rememberLanguages(page.items)
        return page
    }

    private fun rememberLanguages(repositories: List<RepoItem>) {
        val found = repositories.mapNotNull { item -> item.summary.language?.let { LanguageOption(it, item.summary.languageColor) } }
        _languages.update { known -> (known + found).distinctBy { it.name }.sortedBy { it.name.lowercase() } }
    }
}

private fun StarredRepositoriesQuery.Data.toPage(): Page<RepoItem> {
    val page = user?.starredRepositories ?: throw GitHubException.NotFound()
    return Page(page.nodes.orEmpty().mapNotNull { it?.repoFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
}

private fun StarListRepositoriesQuery.Data.toPage(): Page<RepoItem> {
    val page = node?.onUserList?.items ?: throw GitHubException.NotFound()
    return Page(page.nodes.orEmpty().mapNotNull { it?.repoFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
}
