package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.search.graphql.TopicPageQuery
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.SearchSource
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.replacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/** What github.com shows at the top of a topic. Most topics only have a name; [page] is empty for them. */
@Immutable
data class TopicInfo(
    val name: String,
    /** Null when GitHub doesn't know the topic, which can't be starred then. */
    val id: String?,
    val isStarred: Boolean,
    val stars: Int,
    val related: List<String>,
    val page: ExploreDocument,
) {
    val title: String get() = page.title ?: name
    val aliases: List<String> get() = page.list("aliases")
    val logoUrl: String? get() = page.fields["logo"]?.let { "https://raw.githubusercontent.com/github/explore/HEAD/topics/$name/$it" }

    fun starred(star: Boolean) = copy(isStarred = star, stars = stars + if (star) 1 else -1)
}

internal fun TopicPageQuery.Data.toInfo(name: String): TopicInfo {
    val page = ExploreDocument.parse(repository?.`object`?.onBlob?.text.orEmpty())
    return TopicInfo(
        name = name,
        id = topic?.id,
        isStarred = topic?.viewerHasStarred == true,
        stars = topic?.stargazerCount ?: 0,
        // GitHub's own list contains the aliases, which are shown separately.
        related = (page.list("related") + topic?.relatedTopics.orEmpty().map { it.name }).distinct() - page.list("aliases").toSet() - name,
        page = page,
    )
}

/** The repositories on screen. [repositories] belongs to exactly these filters. */
class TopicList(val filters: SearchQuery, val repositories: Pager<RepositoryResult>)

class TopicModel(name: String, github: GitHubClient) : StarringModel(github) {
    // Topics are always lowercase, but links to them don't have to be.
    val name = name.lowercase()
    private val source = SearchSource(github)

    val topic: Loader<TopicInfo> = loader {
        github.cachedQuery(TopicPageQuery(this.name, "HEAD:topics/${this.name}/index.md")).map { Cached(it.value.toInfo(this.name), it.isFresh) }
    }

    /** The description as HTML. */
    val description: Loader<String> = loader {
        topic.state.mapNotNull { state -> state.valueOrNull?.page?.body?.ifEmpty { null } }.distinctUntilChanged()
            .map { Cached(github.renderMarkdown(it), isFresh = true) }
    }

    private val _list = MutableStateFlow(listOf(SearchQuery.parse("sort:stars-desc")))
    val list: StateFlow<TopicList> = _list.asStateFlow()

    fun show(filters: SearchQuery) {
        _list.value = listOf(filters)
    }

    fun toggleStar() {
        val current = topic.state.value.valueOrNull ?: return
        val id = current.id ?: return
        topic.update { it.starred(!current.isStarred) }
        setStarred(id, !current.isStarred, onError = { topic.update { current } })
    }

    override fun replace(repository: RepositoryResult) = list.value.repositories.update { it.replacing(repository) }

    private fun listOf(filters: SearchQuery) =
        TopicList(filters, pager(RepositoryResult::id) { source.repositories("topic:$name $filters", it) })
}
