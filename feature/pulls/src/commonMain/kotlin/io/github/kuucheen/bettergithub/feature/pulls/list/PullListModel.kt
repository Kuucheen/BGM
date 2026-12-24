package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.CountPullsQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.SearchPullsQuery
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** How many open and closed pull requests match the current filters. */
data class PullCounts(val open: Int, val closed: Int)

/**
 * A list of pull requests that is entirely described by a [query]. [scope] limits it, for example to `repo:cli/cli`.
 */
class PullListModel(private val scope: String?, initialQuery: String, private val github: GitHubClient) : ScreenModel() {
    private val _query = MutableStateFlow(SearchQuery.parse(initialQuery))
    val query: StateFlow<SearchQuery> = _query.asStateFlow()

    private val _counts = MutableStateFlow<PullCounts?>(null)
    val counts: StateFlow<PullCounts?> = _counts.asStateFlow()
    private var countJob: Job? = null

    val pulls: Pager<PullSummary> = pager(PullSummary::id) { cursor ->
        if (cursor == null) loadCounts()
        val page = github.query(SearchPullsQuery(_query.value.forSearch(scope), cursor)).search
        Page(
            page.nodes.orEmpty().mapNotNull { it?.pullRow?.toSummary() },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.issueCount,
        )
    }

    fun setQuery(query: SearchQuery) {
        if (query == _query.value) return
        _query.value = query
        pulls.refresh(clear = true)
    }

    private fun loadCounts() {
        val query = _query.value
        countJob?.cancel()
        countJob = viewModelScope.launch {
            try {
                val counts = github.query(CountPullsQuery(query.withOpen(true).forSearch(scope), query.withOpen(false).forSearch(scope)))
                _counts.value = PullCounts(counts.open.issueCount, counts.closed.issueCount)
            } catch (_: GitHubException) {
                // The list reports the same problem.
                _counts.value = null
            }
        }
    }
}
