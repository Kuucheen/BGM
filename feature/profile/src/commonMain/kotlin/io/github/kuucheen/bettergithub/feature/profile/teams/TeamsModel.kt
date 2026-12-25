package io.github.kuucheen.bettergithub.feature.profile.teams

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.graphql.ChildTeamsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.OrganizationAccessQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.TeamsQuery
import io.github.kuucheen.bettergithub.feature.profile.people.OrgAccess
import io.github.kuucheen.bettergithub.feature.profile.people.toAccess
import io.github.kuucheen.bettergithub.feature.profile.repos.TYPING_DELAY
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The teams of an organization: a tree, or a flat list while searching. */
class TeamsModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    val access: Loader<OrgAccess> = loader { github.cachedQuery(OrganizationAccessQuery(org)).map { Cached(it.value.toAccess(), it.isFresh) } }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val teams: Pager<TeamItem> = pager(TeamItem::id) { cursor ->
        val text = query.value.trim().ifEmpty { null }
        val page = github.query(TeamsQuery(org, rootsOnly = text == null, query = text, after = cursor)).organization?.teams ?: throw GitHubException.NotFound()
        Page(page.nodes.orEmpty().mapNotNull { it?.teamFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    private val _open = MutableStateFlow(emptySet<String>())
    val open: StateFlow<Set<String>> = _open.asStateFlow()

    private val _children = MutableStateFlow(emptyMap<String, List<TeamItem>>())
    val children: StateFlow<Map<String, List<TeamItem>>> = _children.asStateFlow()

    init {
        viewModelScope.launch { query.drop(1).debounce(TYPING_DELAY).collect { teams.refresh(clear = true) } }
    }

    fun search(text: String) {
        _query.value = text
    }

    /** Closes all teams, because what is below them may have changed too. */
    fun refresh() {
        _open.value = emptySet()
        _children.value = emptyMap()
        teams.refresh()
    }

    fun toggle(team: TeamItem) {
        if (team.id in _open.value) {
            _open.update { it - team.id }
            return
        }
        _open.update { it + team.id }
        if (team.id in _children.value) return
        action("children:${team.id}", onError = { _open.update { it - team.id } }) {
            val found = github.childTeams(org, team.slug)
            _children.update { it + (team.id to found) }
        }
    }

    fun create(input: TeamInput, onDone: () -> Unit) = action(SAVE_TEAM) {
        github.post<Unit>("/orgs/$org/teams", input.body())
        onDone()
        showMessage("Created ${input.name.trim()}")
        teams.refresh()
    }
}

/** The key of creating or changing a team. */
internal const val SAVE_TEAM = "save team"

internal suspend fun GitHubClient.childTeams(org: String, slug: String): List<TeamItem> = buildList {
    var cursor: String? = null
    do {
        val page = query(ChildTeamsQuery(org, slug, cursor)).organization?.team?.childTeams ?: break
        addAll(page.nodes.orEmpty().mapNotNull { it?.teamFields?.toItem() })
        cursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }
    } while (cursor != null)
}
