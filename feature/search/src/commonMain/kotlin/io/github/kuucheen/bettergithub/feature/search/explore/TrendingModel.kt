package io.github.kuucheen.bettergithub.feature.search.explore

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.SearchSource
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.replacing
import io.github.kuucheen.bettergithub.feature.search.today
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What is on screen. [repositories] belongs to exactly this period and language. */
class TrendingList(val period: TrendingPeriod, val filters: SearchQuery, val repositories: Pager<RepositoryResult>)

class TrendingModel(github: GitHubClient) : StarringModel(github) {
    private val source = SearchSource(github)

    // Lists stay, so that comparing periods doesn't load them again.
    private val pagers = mutableMapOf<String, Pager<RepositoryResult>>()

    private val _list = MutableStateFlow(listOf(TrendingPeriod.Week, SearchQuery()))
    val list: StateFlow<TrendingList> = _list.asStateFlow()

    fun show(period: TrendingPeriod = list.value.period, filters: SearchQuery = list.value.filters) {
        _list.value = listOf(period, filters)
    }

    override fun replace(repository: RepositoryResult) = pagers.values.forEach { pager -> pager.update { it.replacing(repository) } }

    private fun listOf(period: TrendingPeriod, filters: SearchQuery): TrendingList {
        val search = trendingSearch(period, filters, today())
        return TrendingList(period, filters, pagers.getOrPut(search) { pager(RepositoryResult::id) { source.repositories(search, it) } })
    }
}
