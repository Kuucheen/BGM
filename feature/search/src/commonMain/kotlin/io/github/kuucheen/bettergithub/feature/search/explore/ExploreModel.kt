package io.github.kuucheen.bettergithub.feature.search.explore

import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.search.graphql.CollectionsQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.RecommendedRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchIssuesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.StarredRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.results.ConversationResult
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.RestPage
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.TopicResponse
import io.github.kuucheen.bettergithub.feature.search.results.TopicResult
import io.github.kuucheen.bettergithub.feature.search.results.replacing
import io.github.kuucheen.bettergithub.feature.search.results.toResult
import io.github.kuucheen.bettergithub.feature.search.today
import kotlin.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

class ExploreModel(github: GitHubClient) : StarringModel(github) {
    private val stars: Loader<List<StarredRepository>> =
        loader { github.cachedQuery(StarredRepositoriesQuery()).map { Cached(it.value.toStarred(), it.isFresh) } }

    val trending: Loader<List<RepositoryResult>> = loader {
        val search = trendingSearch(TrendingPeriod.Week, SearchQuery(), today())
        github.cachedQuery(SearchRepositoriesQuery(search, PREVIEW, null)).map { response ->
            Cached(response.value.search.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toResult() }, response.isFresh)
        }
    }

    val topics: Loader<List<TopicResult>> = loader {
        github.cachedGet<RestPage<TopicResponse>>("search/topics", "q" to "is:featured", "per_page" to MAX_TOPICS)
            .map { response -> Cached(response.value.items.map { it.toResult() }, response.isFresh) }
    }

    val collections: Loader<List<RepositoryCollection>> =
        loader { github.cachedQuery(CollectionsQuery()).map { Cached(it.value.toCollections().rotated(today().dayOfYear), it.isFresh) } }

    // region Based on the user's stars

    val favoriteTopics: Loader<List<String>> = loader { starred().map { Cached(it.favoriteTopics(), isFresh = true) } }

    val recommendations: Loader<List<RepositoryResult>> = fromStars { starred ->
        val searches = starred.favoriteTopics().map { recommendationSearch(it, today()) }
        if (searches.isEmpty()) return@fromStars null
        // The query always has three searches. With fewer topics some are the same, and so are their results.
        fun search(index: Int) = searches[index % searches.size]
        github.cachedQuery(RecommendedRepositoriesQuery(search(0), search(1), search(2)))
            .map { Cached(it.value.toRecommendations(PREVIEW), it.isFresh) }
    }

    val releases: Loader<List<StarredRelease>> = loader { starred().map { Cached(it.recentReleases(Clock.System.now()), isFresh = true) } }

    val helpWanted: Loader<List<ConversationResult>> = fromStars { starred ->
        val search = starred.helpWantedSearch() ?: return@fromStars null
        github.cachedQuery(SearchIssuesQuery(search, PREVIEW, null, matches = false)).map { response ->
            Cached(response.value.search.edges.orEmpty().mapNotNull { it?.node?.issueInfo?.toResult(emptyList()) }, response.isFresh)
        }
    }

    // endregion

    fun refresh() = listOf(stars, trending, topics, collections, favoriteTopics, recommendations, releases, helpWanted).forEach { it.refresh() }

    override fun replace(repository: RepositoryResult) =
        listOf(trending, recommendations).forEach { list -> list.update { it.replacing(repository) } }

    private fun starred(): Flow<List<StarredRepository>> = stars.state.mapNotNull { state ->
        if (state is LoadState.Failed) throw state.error
        state.valueOrNull
    }.distinctUntilChanged()

    /** Loads what [source] finds for the starred repositories, and nothing if it returns null. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun <T> fromStars(source: (List<StarredRepository>) -> Flow<Cached<List<T>>>?): Loader<List<T>> =
        loader { starred().flatMapLatest { source(it) ?: flowOf(Cached(emptyList(), isFresh = true)) } }

    private companion object {
        const val PREVIEW = 5
        const val MAX_TOPICS = 30
    }
}
