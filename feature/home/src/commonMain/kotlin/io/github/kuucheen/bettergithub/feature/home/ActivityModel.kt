package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.PagerState
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.home.graphql.PullPreviewQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.StarMutation
import io.github.kuucheen.bettergithub.feature.home.graphql.UnstarMutation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement

@Immutable
data class ActivityState(
    val items: List<ActivityItem> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val endReached: Boolean = false,
    val error: GitHubException? = null,
    /** How many events [items] was made from, including hidden ones. */
    val eventCount: Int = 0,
)

/** The parts of a pull request that events don't contain. */
@Immutable
data class PullPreview(val title: String, val state: SubjectState, val additions: Int, val deletions: Int, val comments: Int)

/** What people and repositories the user follows have done. */
class ActivityModel(private val github: GitHubClient, private val settings: HomeSettings, accounts: AccountManager) : ScreenModel() {
    private val path = "users/${accounts.state.value.active?.login.orEmpty()}/received_events"

    private val latest = loader {
        github.cachedGet<List<JsonElement>>(path, "per_page" to PAGE_SIZE).map { Cached(decodeEvents(it.value), it.isFresh) }
    }
    private val older = pager(EventResponse::id) { cursor ->
        val page = github.getPage<JsonElement>(path, cursor ?: "2", perPage = PAGE_SIZE)
        Page(decodeEvents(page.items), page.nextCursor)
    }
    private val olderWanted = MutableStateFlow(false)
    private val olderState = olderWanted.flatMapLatest { if (it) older.state else flowOf(PagerState()) }

    val hiddenKinds: StateFlow<Set<ActivityKind>> = settings.hiddenActivity.flow.map(::parseKinds)
        .stateIn(viewModelScope, SharingStarted.Eagerly, parseKinds(settings.hiddenActivity.value))

    val state: StateFlow<ActivityState> = combine(latest.state, olderState, hiddenKinds) { first, more, hidden ->
        val events = (first.valueOrNull.orEmpty() + more.items).distinctBy { it.id }
        ActivityState(
            items = groupActivity(events).filter { it.action.kind !in hidden },
            loading = first is LoadState.Loading,
            refreshing = (first as? LoadState.Loaded)?.refreshing == true,
            endReached = more.endReached,
            error = (first as? LoadState.Failed)?.error ?: more.error,
            eventCount = events.size,
        )
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, ActivityState())

    private val detailsStore = RepoDetailsStore(github)
    val details: StateFlow<Map<String, RepoDetails>> = detailsStore.details

    private val _pulls = MutableStateFlow<Map<ActivitySubject.Conversation, PullPreview>>(emptyMap())
    val pulls: StateFlow<Map<ActivitySubject.Conversation, PullPreview>> = _pulls.asStateFlow()
    private val requestedPulls = mutableSetOf<ActivitySubject.Conversation>()

    init {
        viewModelScope.launch {
            state.collect { state ->
                detailsStore.load(state.items.flatMap { it.subjects }.filterIsInstance<ActivitySubject.Repository>().map { it.repo })
            }
        }
    }

    fun refresh() {
        latest.refresh()
        // New events push others from the first page to the second.
        if (olderWanted.value) older.refresh()
    }

    fun retry() = if (latest.state.value is LoadState.Failed) latest.refresh() else older.retry()

    /** Called whenever the end of the feed is in view. */
    fun loadMore() {
        if (state.value.loading || state.value.error != null) return
        if (olderWanted.value) older.loadMore() else olderWanted.value = true
    }

    fun setHidden(kind: ActivityKind, hidden: Boolean) {
        val kinds = if (hidden) hiddenKinds.value + kind else hiddenKinds.value - kind
        settings.hiddenActivity.value = kinds.joinToString(",") { it.name }
    }

    /** Loads the title of a pull request once its card is visible. Without it the card only shows the number. */
    fun loadPull(pull: ActivitySubject.Conversation) {
        if (!requestedPulls.add(pull)) return
        viewModelScope.launch {
            try {
                github.cachedQuery(PullPreviewQuery(pull.repo.owner, pull.repo.name, pull.number)).collect { response ->
                    response.value.repository?.pullRequest?.let { data -> _pulls.update { it + (pull to data.toPreview()) } }
                }
            } catch (_: GitHubException) {
                requestedPulls -= pull
            }
        }
    }

    fun toggleStar(repo: RepoDetails) {
        val key = "star:${repo.id}"
        val star = !repo.isStarred
        fun apply(starred: Boolean) = detailsStore.change(repo.id) {
            it.copy(isStarred = starred, summary = it.summary.copy(stars = it.summary.stars + if (starred) 1 else -1))
        }
        apply(star)
        action(key, onError = { apply(!star) }) {
            if (star) github.mutate(StarMutation(repo.id)) else github.mutate(UnstarMutation(repo.id))
        }
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}

private fun parseKinds(text: String): Set<ActivityKind> =
    text.split(',').mapNotNull { name -> ActivityKind.entries.firstOrNull { it.name == name } }.toSet()

/** Payloads differ a lot and change from time to time. An event the app can't read must not hide all others. */
internal fun decodeEvents(events: List<JsonElement>): List<EventResponse> = events.mapNotNull {
    try {
        GitHubClient.json.decodeFromJsonElement<EventResponse>(it)
    } catch (_: SerializationException) {
        null
    }
}

private fun PullPreviewQuery.PullRequest.toPreview() = PullPreview(
    title = title,
    state = when (state) {
        PullRequestState.MERGED -> SubjectState.PullMerged
        PullRequestState.CLOSED -> SubjectState.PullClosed
        else -> if (isDraft) SubjectState.PullDraft else SubjectState.PullOpen
    },
    additions = additions,
    deletions = deletions,
    comments = comments.totalCount,
)
