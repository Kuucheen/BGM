package io.github.kuucheen.bettergithub.feature.discussions.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.DiscussionOverviewQuery
import io.github.kuucheen.bettergithub.feature.discussions.toUi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What a list of discussions starts with. Without [repo] it covers all repositories. */
data class DiscussionListStart(val repo: RepoId?, val filters: DiscussionFilters)

/** A discussion on top of the list. [gradient] has the colors its card got from the person who pinned it. */
@Immutable
data class PinnedDiscussion(val discussion: DiscussionItem, val gradient: List<String>)

/** What a repository shows around its discussions. */
@Immutable
data class DiscussionOverview(
    val categories: List<CategoryUi>,
    val pinned: List<PinnedDiscussion>,
    val isEnabled: Boolean,
    val isArchived: Boolean,
)

class DiscussionListModel(private val start: DiscussionListStart, private val github: GitHubClient) : ScreenModel() {
    private val _filters = MutableStateFlow(start.filters)
    val filters: StateFlow<DiscussionFilters> = _filters.asStateFlow()

    private val _text = MutableStateFlow(start.filters.text)

    /** What is in the search field. The list follows as soon as the user pauses typing. */
    val text: StateFlow<String> = _text.asStateFlow()

    private var typing: Job? = null

    val overview: Loader<DiscussionOverview> = loader {
        val repo = checkNotNull(start.repo) { "Only repositories have categories" }
        github.cachedQuery(DiscussionOverviewQuery(repo.owner, repo.name)).map { cached ->
            Cached(cached.value.toOverview() ?: throw GitHubException.NotFound(), cached.isFresh)
        }
    }

    val discussions: Pager<DiscussionItem> = pager(DiscussionItem::id) { cursor ->
        val filters = _filters.value
        github.searchDiscussions(filters.toSearch(start.repo, filters.category?.let { categoryName(it) }), cursor)
    }

    private suspend fun categoryName(slug: String): String {
        val loaded = overview.state.first { it !is LoadState.Loading }.valueOrNull
        return loaded?.categories?.firstOrNull { it.slug == slug }?.name ?: slug
    }

    fun type(text: String) {
        _text.value = text
        typing?.cancel()
        typing = viewModelScope.launch {
            delay(TYPING_PAUSE)
            search()
        }
    }

    /** Searches for what was typed without waiting. */
    fun search() = filter(_filters.value.copy(text = _text.value))

    fun filter(filters: DiscussionFilters) {
        typing?.cancel()
        _text.value = filters.text
        if (filters == _filters.value) return
        _filters.value = filters
        discussions.refresh(clear = true)
    }

    private companion object {
        const val TYPING_PAUSE = 600L
    }
}

private fun DiscussionOverviewQuery.Data.toOverview(): DiscussionOverview? = repository?.let { data ->
    DiscussionOverview(
        categories = data.discussionCategories.nodes.orEmpty().mapNotNull { it?.categoryFields?.toUi() },
        pinned = data.pinnedDiscussions.nodes.orEmpty().filterNotNull().map {
            PinnedDiscussion(it.discussion.listDiscussion.toItem(), it.gradientStopColors)
        },
        isEnabled = data.hasDiscussionsEnabled,
        isArchived = data.isArchived,
    )
}
