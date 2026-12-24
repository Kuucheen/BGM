package io.github.kuucheen.bettergithub.feature.home

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.home.graphql.NeedsAttentionQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.ProjectCountQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.WorkCountsQuery
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
private data class CodespacesResponse(val totalCount: Int)

@Serializable
private data class AgentTasksResponse(val totalActiveCount: Int = 0)

/** Everything on the start page except for the activity feed, which has its own [ActivityModel]. */
class HomeModel(
    private val github: GitHubClient,
    private val recents: RecentStore,
    accounts: AccountManager,
) : ScreenModel() {
    val login: String = accounts.state.value.active?.login.orEmpty()

    private val counts = loader { github.cachedQuery(WorkCountsQuery()).map { Cached(it.value.toCounts(), it.isFresh) } }

    // These need permissions that not every token has. Loaded one by one, they can fail without affecting the others.
    private val projects = countLoader(WorkItem.Projects) {
        github.cachedQuery(ProjectCountQuery()).map { Cached(it.value.viewer.projectsV2.totalCount, it.isFresh) }
    }
    private val codespaces = countLoader(WorkItem.Codespaces) {
        github.cachedGet<CodespacesResponse>("user/codespaces", "per_page" to 1).map { Cached(it.value.totalCount, it.isFresh) }
    }
    private val agentTasks = countLoader(WorkItem.CopilotTasks) {
        github.cachedGet<AgentTasksResponse>("agents/tasks", "per_page" to 1).map { Cached(it.value.totalActiveCount, it.isFresh) }
    }

    /** Contains only the counts that are known. */
    val workCounts: StateFlow<Map<WorkItem, Int>> =
        combine(counts.state, projects.state, codespaces.state, agentTasks.state) { parts ->
            parts.fold(emptyMap<WorkItem, Int>()) { all, part -> all + part.valueOrNull.orEmpty() }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val attention: Loader<List<AttentionItem>> =
        loader { github.cachedQuery(NeedsAttentionQuery()).map { Cached(it.value.toAttentionItems(), it.isFresh) } }

    val favorites: StateFlow<List<RepoId>> = repositories(RecentStore.FAVORITES)
    val recentRepositories: StateFlow<List<RepoId>> = repositories(RecentStore.REPOSITORIES)

    private val detailsStore = RepoDetailsStore(github)
    val details: StateFlow<Map<String, RepoDetails>> = detailsStore.details

    private var refreshedAt = Clock.System.now()

    init {
        // Two requests, because the favorites change much less often and are then answered from the cache.
        viewModelScope.launch { favorites.collect { detailsStore.load(it) } }
        viewModelScope.launch { recentRepositories.collect { detailsStore.load(it) } }
    }

    fun refresh() {
        refreshedAt = Clock.System.now()
        listOf(counts, projects, codespaces, agentTasks, attention).forEach { it.refresh() }
        viewModelScope.launch { detailsStore.load(favorites.value + recentRepositories.value, again = true) }
    }

    /** Called when the user comes back to the start page. */
    fun refreshIfStale() {
        if (Clock.System.now() - refreshedAt > STALE_AFTER) refresh()
    }

    fun setFavorites(repos: List<RepoId>) = recents.set(RecentStore.FAVORITES, repos.map { "$it" })

    fun toggleFavorite(repo: RepoId) {
        val current = favorites.value
        setFavorites(if (current.any { it.key == repo.key }) current.filter { it.key != repo.key } else current + repo)
    }

    fun forgetRecent(repo: RepoId) = recents.remove(RecentStore.REPOSITORIES, "$repo")

    private fun repositories(list: String): StateFlow<List<RepoId>> {
        val stored = recents.observe(list)
        fun parse(names: List<String>) = names.mapNotNull(RepoId::parse)
        return stored.map(::parse).stateIn(viewModelScope, SharingStarted.Eagerly, parse(stored.value))
    }

    private fun countLoader(item: WorkItem, source: () -> Flow<Cached<Int>>): Loader<Map<WorkItem, Int>> =
        loader { source().map { Cached(mapOf(item to it.value), it.isFresh) } }

    private companion object {
        val STALE_AFTER = 2.minutes
    }
}

private fun WorkCountsQuery.Data.toCounts() = mapOf(
    WorkItem.Issues to issues.issueCount,
    WorkItem.PullRequests to pulls.issueCount,
    WorkItem.ReviewRequests to reviewRequests.issueCount,
    WorkItem.Discussions to viewer.repositoryDiscussions.totalCount,
    WorkItem.Repositories to viewer.repositories.totalCount,
    WorkItem.Organizations to viewer.organizations.totalCount,
    WorkItem.Starred to viewer.starredRepositories.totalCount,
    WorkItem.Gists to viewer.gists.totalCount,
)
