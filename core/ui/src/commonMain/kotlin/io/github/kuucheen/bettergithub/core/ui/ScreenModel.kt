package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a screen knows about something it loads. */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>

    data class Failed(val error: GitHubException) : LoadState<Nothing>

    /** [refreshing] is true while a newer version is on its way, for example after showing a cached one. */
    data class Loaded<T>(val value: T, val refreshing: Boolean = false) : LoadState<T>

    val valueOrNull: T? get() = (this as? Loaded)?.value
}

/**
 * Base class of all view models.
 *
 * Use [loader] for a single thing, [pager] for lists and [action] for everything that changes something on GitHub.
 */
abstract class ScreenModel : ViewModel() {
    private val messageChannel = Channel<String>(Channel.BUFFERED)

    /** Short messages for the user. Screens show them with [ShowMessages]. */
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private val _running = MutableStateFlow<Set<String>>(emptySet())

    /** Keys of the actions in progress, for showing spinners on buttons. */
    val running: StateFlow<Set<String>> = _running.asStateFlow()

    fun showMessage(message: String) {
        messageChannel.trySend(message)
    }

    /** Loads something from a flow such as `cachedQuery`, which may deliver a stored value first. */
    protected fun <T> loader(source: () -> Flow<Cached<T>>): Loader<T> = Loader(viewModelScope, ::showMessage, source)

    /** Loads something that is not worth caching. */
    protected fun <T> freshLoader(source: suspend () -> T): Loader<T> =
        Loader(viewModelScope, ::showMessage) { flow { emit(Cached(source(), isFresh = true)) } }

    /** Loads a list page by page. [key] identifies entries, so that pages which shifted don't show anything twice. */
    protected fun <T : Any> pager(key: (T) -> Any, source: suspend (cursor: String?) -> Page<T>): Pager<T> =
        Pager(viewModelScope, ::showMessage, key, source)

    /**
     * Runs a change on GitHub. Only one action per [key] runs at a time, and errors are shown as a message.
     *
     * For instant feedback change the state before calling this and undo that in [onError].
     */
    protected fun action(key: String = "action", onError: (GitHubException) -> Unit = {}, block: suspend () -> Unit): Job =
        viewModelScope.launch {
            if (key in _running.value) return@launch
            _running.update { it + key }
            try {
                block()
            } catch (e: GitHubException) {
                onError(e)
                showMessage(e.message)
            } finally {
                _running.update { it - key }
            }
        }
}

/** Shows the messages of [model] as toasts. Every screen with a [ScreenModel] calls this once. */
@Composable
fun ShowMessages(model: ScreenModel) {
    val toaster = LocalToaster.current
    LaunchedEffect(model, toaster) { model.messages.collect(toaster::show) }
}

/** Loads one thing and keeps showing the old version while a newer one is loading. Starts on first use of [state]. */
class Loader<T> internal constructor(
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val source: () -> Flow<Cached<T>>,
) {
    private val _state = MutableStateFlow<LoadState<T>>(LoadState.Loading)
    private var job: Job? = null

    val state: StateFlow<LoadState<T>>
        get() {
            if (job == null) refresh()
            return _state.asStateFlow()
        }

    fun refresh() {
        job?.cancel()
        job = scope.launch { load() }
    }

    /** Refreshes and waits for the result, for use inside an action. */
    suspend fun reload() {
        refresh()
        job?.join()
    }

    /** Changes the loaded value locally, for example right after the user starred something. */
    fun update(change: (T) -> T) {
        _state.update { if (it is LoadState.Loaded) it.copy(value = change(it.value)) else it }
    }

    private suspend fun load() {
        _state.update { if (it is LoadState.Loaded) it.copy(refreshing = true) else LoadState.Loading }
        try {
            var hadValue = _state.value is LoadState.Loaded
            source().collect { result ->
                // On a manual refresh the stored version is older than what is already on screen.
                if (result.isFresh || !hadValue) _state.value = LoadState.Loaded(result.value, refreshing = !result.isFresh)
                hadValue = true
            }
        } catch (e: GitHubException) {
            val current = _state.value
            if (current is LoadState.Loaded) {
                _state.value = current.copy(refreshing = false)
                showMessage(e.message)
            } else {
                _state.value = LoadState.Failed(e)
            }
        }
    }
}

data class PagerState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val endReached: Boolean = false,
    val error: GitHubException? = null,
    val totalCount: Int? = null,
) {
    val isEmpty: Boolean get() = items.isEmpty() && endReached && !loading
}

/** Loads a list page by page. Starts on first use of [state]; `PagedList` calls [loadMore] while scrolling. */
class Pager<T : Any> internal constructor(
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val key: (T) -> Any,
    private val source: suspend (cursor: String?) -> Page<T>,
) {
    private val _state = MutableStateFlow(PagerState<T>())
    private var cursor: String? = null
    private var job: Job? = null

    val state: StateFlow<PagerState<T>>
        get() {
            if (job == null) start(first = true)
            return _state.asStateFlow()
        }

    /** Loads the list again from the start. With [clear] the old entries disappear, as they should when a filter changes. */
    fun refresh(clear: Boolean = false) {
        if (clear) _state.value = PagerState()
        start(first = true)
    }

    fun loadMore() {
        val current = _state.value
        if (!current.loading && !current.refreshing && !current.endReached && current.error == null) start(first = false)
    }

    fun retry() = start(first = _state.value.items.isEmpty())

    /** Changes the loaded entries locally, for example after deleting one. */
    fun update(change: (List<T>) -> List<T>) = _state.update { it.copy(items = change(it.items)) }

    private fun start(first: Boolean) {
        job?.cancel()
        job = scope.launch {
            _state.update { it.copy(loading = true, refreshing = first && it.items.isNotEmpty(), error = null) }
            try {
                val page = source(if (first) null else cursor)
                cursor = page.nextCursor
                _state.update { old ->
                    PagerState(
                        items = if (first) page.items.distinctBy(key) else (old.items + page.items).distinctBy(key),
                        loading = false,
                        endReached = page.nextCursor == null,
                        totalCount = page.totalCount ?: old.totalCount.takeIf { !first },
                    )
                }
            } catch (e: GitHubException) {
                val hasItems = _state.value.items.isNotEmpty()
                _state.update { it.copy(loading = false, refreshing = false, error = e) }
                if (first && hasItems) {
                    showMessage(e.message)
                    _state.update { it.copy(error = null) }
                }
            }
        }
    }
}
