package io.github.kuucheen.bettergithub.feature.gists

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.GistOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.GistOrderField
import io.github.kuucheen.bettergithub.core.network.graphql.type.GistPrivacy
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistsByIdQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.MyGistsQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.UserGistsQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.fragment.GistPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

enum class GistList(val title: String) { All("All gists"), Starred("Starred"), Discover("Discover") }

enum class GistVisibility(val title: String, internal val privacy: GistPrivacy) {
    All("All", GistPrivacy.ALL),
    Public("Public", GistPrivacy.PUBLIC),
    Secret("Secret", GistPrivacy.SECRET),
}

enum class GistSort(val title: String, internal val field: GistOrderField, internal val direction: OrderDirection) {
    RecentlyCreated("Recently created", GistOrderField.CREATED_AT, OrderDirection.DESC),
    LeastRecentlyCreated("Least recently created", GistOrderField.CREATED_AT, OrderDirection.ASC),
    RecentlyUpdated("Recently updated", GistOrderField.UPDATED_AT, OrderDirection.DESC),
    LeastRecentlyUpdated("Least recently updated", GistOrderField.UPDATED_AT, OrderDirection.ASC),
    ;

    val byUpdate get() = field == GistOrderField.UPDATED_AT
}

data class GistFilter(
    val list: GistList = GistList.All,
    val visibility: GistVisibility = GistVisibility.All,
    val sort: GistSort = GistSort.RecentlyCreated,
)

@Serializable
private data class GistReference(val nodeId: String)

/** The gists of [login], or the user's own when it is null. */
class GistsModel(private val login: String?, private val github: GitHubClient, accounts: AccountManager, changes: GistChanges) : ScreenModel() {
    /** Only the user's own list has starred and secret gists. */
    val isMine: Boolean = login == null || login.equals(accounts.state.value.active?.login, ignoreCase = true)

    val webUrl: String = github.host.gistUrl + (login ?: accounts.state.value.active?.login).orEmpty()

    private val _filter = MutableStateFlow(GistFilter())
    val filter: StateFlow<GistFilter> = _filter.asStateFlow()

    val gists: Pager<GistSummary> = pager(GistSummary::name) { cursor ->
        when (_filter.value.list) {
            GistList.All -> owned(_filter.value, cursor)
            GistList.Starred -> listed("/gists/starred", cursor)
            GistList.Discover -> listed("/gists/public", cursor)
        }
    }

    init {
        viewModelScope.launch { changes.flow.collect(::follow) }
    }

    fun show(filter: GistFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        gists.refresh(clear = true)
    }

    private suspend fun owned(filter: GistFilter, cursor: String?): Page<GistSummary> {
        val order = GistOrder(field = filter.sort.field, direction = filter.sort.direction)
        val page = if (isMine) {
            github.query(MyGistsQuery(filter.visibility.privacy, order, cursor)).viewer.gists.gistPage
        } else {
            val user = github.query(UserGistsQuery(login!!, filter.visibility.privacy, order, cursor)).user
            // Organizations can't have gists.
            user?.gists?.gistPage ?: throw GitHubException.NotFound()
        }
        return page.toPage()
    }

    private suspend fun listed(path: String, cursor: String?): Page<GistSummary> {
        val page = github.getPage<GistReference>(path, cursor, perPage = 20)
        if (page.items.isEmpty()) return Page(emptyList(), page.nextCursor)
        val gists = github.query(GistsByIdQuery(page.items.map { it.nodeId })).nodes
        return Page(gists.mapNotNull { it?.gistRow?.toSummary() }, page.nextCursor)
    }

    private fun follow(change: GistChange) {
        when (change) {
            GistChange.Saved -> gists.refresh()
            is GistChange.Deleted -> gists.update { list -> list.filter { it.name != change.name } }
            is GistChange.Starred -> gists.update { list ->
                if (_filter.value.list == GistList.Starred && !change.starred) {
                    list.filter { it.name != change.name }
                } else {
                    list.map { if (it.name == change.name) it.copy(stars = it.stars + if (change.starred) 1 else -1) else it }
                }
            }
        }
    }
}

/** Where gists live: a subdomain of their own on github.com, a path on enterprise servers. */
private val GitHubHost.gistUrl get() = if (this == GitHubHost.GitHubCom) "https://gist.github.com/" else "$webUrl/gist/"

private fun GistPage.toPage() = Page(
    items = nodes.orEmpty().mapNotNull { it?.gistRow?.toSummary() },
    nextCursor = pageInfo.endCursor.takeIf { pageInfo.hasNextPage },
    totalCount = totalCount,
)
