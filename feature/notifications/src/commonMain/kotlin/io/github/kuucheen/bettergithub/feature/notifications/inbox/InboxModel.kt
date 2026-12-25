package io.github.kuucheen.bettergithub.feature.notifications.inbox

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.PagerState
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.SubjectDetails
import io.github.kuucheen.bettergithub.feature.notifications.THREADS_PER_PAGE
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPermission
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import io.github.kuucheen.bettergithub.feature.notifications.findRoute
import io.github.kuucheen.bettergithub.feature.notifications.route
import io.github.kuucheen.bettergithub.feature.notifications.subjectDetails
import io.ktor.client.HttpClient
import io.ktor.client.statement.HttpReceivePipeline
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the user chose to see. */
data class InboxFilter(val view: InboxView, val unreadOnly: Boolean, val query: InboxQuery, val grouping: Grouping)

data class InboxState(
    val filter: InboxFilter,
    /** Everything loaded for the view, before the query narrows it down. */
    val loaded: List<NotificationThread> = emptyList(),
    val groups: List<ThreadGroup> = emptyList(),
    val savedIds: Set<String> = emptySet(),
    val unreadCount: UnreadCount? = null,
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val endReached: Boolean = false,
    val error: GitHubException? = null,
    /** More would be loaded to complete the filtered list, but enough is enough until the user asks for it. */
    val isPaused: Boolean = false,
) {
    val threads: List<NotificationThread> = groups.flatMap { it.threads }
}

/** The number of unread notifications, or how many there are at least while not [isExact]. */
data class UnreadCount(val value: Int, val isExact: Boolean) {
    override fun toString() = if (isExact) "$value" else "$value+"
}

class InboxModel(
    private val github: GitHubClient,
    private val triage: Triage,
    private val store: InboxStore,
    private val pollInterval: PollInterval,
    private val platform: NotificationPlatform?,
    private val preferences: NotificationPreferences,
    private val onSeen: (List<NotificationThread>) -> Unit,
    settings: AppSettings,
) : ScreenModel() {
    private val unreadOnly = settings.boolean("inbox_unread_only", false)
    private val grouping = settings.enum("inbox_grouping", Grouping.Date, Grouping.entries)

    private val unread by lazy { threadPager("is_done" to false) }
    private val all by lazy { threadPager("all" to true, "is_done" to false) }
    private val done by lazy { threadPager("all" to true, "is_done" to true) }

    private val filter = MutableStateFlow(InboxFilter(InboxView.Inbox, unreadOnly.value, InboxQuery(), grouping.value))

    /** Read here, but still listed as unread until the user refreshes, so they can be marked as done afterwards. */
    private val opened = MutableStateFlow<List<NotificationThread>>(emptyList())

    /** Filters and groups only cover what is loaded, so with them the list loads by itself up to this length. */
    private val loadLimit = MutableStateFlow(LOAD_STEP)

    private val _details = MutableStateFlow<Map<String, SubjectDetails>>(emptyMap())
    val details: StateFlow<Map<String, SubjectDetails>> = _details.asStateFlow()
    private val detailsRequested = mutableSetOf<String>()

    private val _selection = MutableStateFlow<Set<String>>(emptySet())
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    private val destinationChannel = Channel<Route>(Channel.BUFFERED)

    /** Screens to open for notifications the user tapped. */
    val destinations: Flow<Route> = destinationChannel.receiveAsFlow()

    val customFilters: StateFlow<List<CustomFilter>> = store.filters.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val undoable: StateFlow<TriageStep?> = triage.undoable

    /** True until the user decided whether the system may show notifications. */
    val offersAlerts: StateFlow<Boolean> = combine(platform?.permission ?: flowOf(null), preferences.offerDeclined.flow) { permission, declined ->
        permission == NotificationPermission.NotAsked && !declined
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val savedPage = store.saved.map { PagerState(it, loading = false, endReached = true) }

    val state: StateFlow<InboxState> = combine(
        filter,
        filter.map { it.view to it.unreadOnly }.distinctUntilChanged().flatMapLatest { pagerFor(filter.value)?.state ?: savedPage },
        combine(unread.state, triage.changes, opened, ::LocalState),
        store.saved,
        loadLimit,
        ::buildState,
    ).flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, InboxState(filter.value))

    private class LocalState(val unread: PagerState<NotificationThread>, val changes: LocalChanges, val opened: List<NotificationThread>)

    init {
        viewModelScope.launch { triage.errors.collect(::showMessage) }
        viewModelScope.launch { state.collect { if (it.needsEverything && !it.isPaused) pagerFor(it.filter)?.loadMore() } }
    }

    private fun buildState(
        filter: InboxFilter,
        page: PagerState<NotificationThread>,
        local: LocalState,
        saved: List<NotificationThread>,
        limit: Int,
    ): InboxState {
        val isInbox = filter.view == InboxView.Inbox
        val listed = if (isInbox && filter.unreadOnly) (page.items + local.opened).distinctBy { it.id }.sortedByDescending { it.updatedAt } else page.items
        // Saved and done notifications stay where they are, whatever happens to them in the inbox.
        val loaded = if (isInbox) listed.mapNotNull(local.changes::applyTo) else listed
        val openedIds = local.opened.mapTo(HashSet()) { it.id }
        val visible = loaded.filter { (!isInbox || !filter.unreadOnly || it.unread || it.id in openedIds) && filter.query.matches(it) }
        val unreadCount = UnreadCount(local.unread.items.count { local.changes.applyTo(it)?.unread == true }, local.unread.endReached)
        val state = InboxState(
            filter = filter,
            loaded = loaded,
            groups = visible.groupedBy(filter.grouping, Clock.System.now()),
            savedIds = saved.mapTo(HashSet()) { it.id },
            unreadCount = unreadCount.takeUnless { local.unread.loading && local.unread.items.isEmpty() },
            loading = page.loading,
            refreshing = page.refreshing,
            endReached = page.endReached,
            error = page.error,
        )
        return state.copy(isPaused = state.needsEverything && page.items.size >= limit && !page.endReached)
    }

    private val InboxState.needsEverything
        get() = (filter.view == InboxView.Inbox && filter.unreadOnly) || !filter.query.isEmpty || filter.grouping == Grouping.Repository

    // region Loading

    private fun threadPager(vararg parameters: Pair<String, Any>): Pager<NotificationThread> {
        lateinit var pager: Pager<NotificationThread>
        pager = pager(NotificationThread::id) { cursor ->
            if (cursor != null) {
                github.getPage("/notifications", cursor, *parameters, perPage = THREADS_PER_PAGE)
            } else {
                firstPage(parameters) { stored -> pager.update { it.ifEmpty { stored } } }
            }
        }
        return pager
    }

    /** Loads the newest notifications. [onStored] receives those from last time as long as GitHub hasn't answered. */
    private suspend fun firstPage(parameters: Array<out Pair<String, Any>>, onStored: (List<NotificationThread>) -> Unit = {}): Page<NotificationThread> {
        var threads = emptyList<NotificationThread>()
        github.cachedGet<List<NotificationThread>>("/notifications", *parameters, "per_page" to THREADS_PER_PAGE).collect {
            if (it.isFresh) threads = it.value else onStored(it.value)
        }
        onSeen(threads.filter { it.unread })
        return Page(threads, nextCursor = "2".takeIf { threads.size == THREADS_PER_PAGE })
    }

    private fun pagerFor(filter: InboxFilter): Pager<NotificationThread>? = when (filter.view) {
        InboxView.Inbox -> if (filter.unreadOnly) unread else all
        InboxView.Done -> done
        InboxView.Saved -> null
    }

    fun refresh() {
        opened.value = emptyList()
        detailsRequested.clear()
        pagerFor(filter.value)?.refresh()
        if (filter.value.view == InboxView.Inbox && !filter.value.unreadOnly) unread.refresh()
    }

    fun retry() {
        pagerFor(filter.value)?.retry()
    }

    fun loadMore() {
        pagerFor(filter.value)?.loadMore()
    }

    /** Continues after [InboxState.isPaused]. */
    fun loadOlder() = loadLimit.update { it + LOAD_STEP }

    /** Looks for new notifications as often as GitHub allows, for as long as it is running. */
    suspend fun poll() {
        while (true) {
            delay(pollInterval.untilNext(Clock.System.now()))
            pollInterval.lastPoll = Clock.System.now()
            try {
                fetchNewest(unread, "is_done" to false)
                if (filter.value.view == InboxView.Inbox && !filter.value.unreadOnly) fetchNewest(all, "all" to true, "is_done" to false)
            } catch (_: GitHubException) {
                // The next round may work, and until then the list is still right.
            }
        }
    }

    private suspend fun fetchNewest(pager: Pager<NotificationThread>, vararg parameters: Pair<String, Any>) {
        val newest = firstPage(parameters)
        pager.update { mergeNewest(it, newest.items, isComplete = newest.nextCursor == null) }
    }

    /** Loads states and last comments of [threads]. Called with what is on screen, since most of a long list is never seen. */
    fun loadDetails(threads: List<NotificationThread>) {
        val missing = threads.filter { it.number != null && detailsRequested.add("${it.id}@${it.updatedAt}") }
        if (missing.isEmpty()) return
        viewModelScope.launch { github.subjectDetails(missing).collect { found -> _details.update { it + found } } }
    }

    // endregion

    // region Choosing what to see

    fun show(view: InboxView, query: InboxQuery = InboxQuery()) {
        val target = query.view ?: view
        if (target == InboxView.Done && filter.value.view != target) done.refresh()
        change { it.copy(view = target, query = query) }
    }

    fun setUnreadOnly(value: Boolean) {
        unreadOnly.value = value
        opened.value = emptyList()
        change { it.copy(unreadOnly = value) }
    }

    fun setGrouping(value: Grouping) {
        grouping.value = value
        change { it.copy(grouping = value) }
    }

    fun setQuery(query: InboxQuery) = change { it.copy(query = query, view = query.view ?: it.view) }

    private fun change(transform: (InboxFilter) -> InboxFilter) {
        loadLimit.value = LOAD_STEP
        clearSelection()
        filter.update(transform)
    }

    fun saveFilter(filter: CustomFilter, replaces: CustomFilter? = null) {
        val filters = customFilters.value
        store.setFilters(if (replaces in filters) filters.map { if (it == replaces) filter else it } else filters + filter)
    }

    fun deleteFilter(filter: CustomFilter) = store.setFilters(customFilters.value - filter)

    // endregion

    fun acceptAlerts() {
        preferences.enabled.value = true
        platform?.updateSchedule()
        platform?.requestPermission()
    }

    fun declineAlerts() {
        preferences.offerDeclined.value = true
    }

    // region Triage

    fun open(thread: NotificationThread) {
        opened.update { list -> list.filter { it.id != thread.id } + thread }
        triage.opened(thread)
        val route = thread.route()
        if (route != null) {
            destinationChannel.trySend(route)
        } else {
            action(openKey(thread)) { destinationChannel.send(github.findRoute(thread)) }
        }
    }

    /** The key in [running] while the target of [thread] is looked up. */
    fun openKey(thread: NotificationThread) = "open:${thread.id}"

    fun perform(action: TriageAction, threads: List<NotificationThread>) {
        clearSelection()
        val affected = if (action == TriageAction.Read) threads.filter { it.unread } else threads
        val ids = affected.mapTo(HashSet()) { it.id }
        opened.update { list -> list.filter { it.id !in ids } }
        triage.perform(TriageStep(action, affected))
    }

    /** Marks the whole inbox as read, including what isn't loaded yet. */
    fun markEverythingRead() {
        clearSelection()
        opened.value = emptyList()
        val listed = (state.value.loaded + unread.state.value.items).distinctBy { it.id }
        triage.perform(TriageStep(TriageAction.Read, listed.filter { it.unread }, everything = true))
    }

    fun undo() = triage.undo()

    /** Sends what can still be undone, because the app goes to the background and may not come back. */
    fun commit() = triage.commit()

    fun toggleSaved(threads: List<NotificationThread>) {
        clearSelection()
        val ids = threads.mapTo(HashSet()) { it.id }
        if (state.value.savedIds.containsAll(ids)) {
            store.unsave(ids)
            showMessage(if (ids.size == 1) "Removed from saved" else "Removed ${ids.size} from saved")
        } else {
            store.save(threads)
            showMessage(if (ids.size == 1) "Saved on this device" else "Saved ${ids.size} on this device")
        }
    }

    fun toggleSelected(threadId: String) = _selection.update { if (threadId in it) it - threadId else it + threadId }

    fun selectAll() {
        _selection.value = state.value.threads.mapTo(LinkedHashSet()) { it.id }
    }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    // endregion

    private companion object {
        const val LOAD_STEP = 500
    }
}

/** Remembers how long GitHub wants apps to wait between two looks at the notifications, as told in every response. */
class PollInterval(http: HttpClient) {
    var seconds = 60
        private set
    var lastPoll: Instant = Clock.System.now()

    init {
        http.receivePipeline.intercept(HttpReceivePipeline.State) { response ->
            response.headers["X-Poll-Interval"]?.toIntOrNull()?.let { seconds = it }
        }
    }

    fun untilNext(now: Instant) = (lastPoll + seconds.seconds - now).coerceAtLeast(2.seconds)
}
