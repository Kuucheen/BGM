package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

private const val TYPING_PAUSE_MILLIS = 250L

/** Results GitHub finds for [query]. */
@Stable
internal class RemoteSearch<T> {
    var query by mutableStateOf("")
    var items by mutableStateOf<List<T>>(emptyList())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
}

/** Loads the first results right away, and again whenever the user pauses typing. [load] gets null instead of an empty query. */
@Composable
internal fun <T> rememberRemoteSearch(vararg keys: Any?, load: suspend GitHubClient.(query: String?) -> List<T>): RemoteSearch<T> {
    val github = koinInject<GitHubClient>()
    val search = remember(*keys) { RemoteSearch<T>() }
    LaunchedEffect(search, search.query) {
        search.loading = true
        if (search.query.isNotEmpty()) delay(TYPING_PAUSE_MILLIS)
        try {
            search.items = github.load(search.query.trim().ifEmpty { null })
            search.error = null
        } catch (e: GitHubException) {
            search.items = emptyList()
            search.error = e.message
        }
        search.loading = false
    }
    return search
}

/** What a panel lists: without a query everything selected comes along, even if GitHub didn't return it. */
internal fun <T> panelItems(found: List<T>, selected: List<T>, query: String, key: (T) -> Any?): List<T> {
    // The selected objects may be older than the found ones, but the panel compares them.
    val known = found.map { item -> selected.firstOrNull { key(it) == key(item) } ?: item }
    return if (query.isBlank()) (selected + known).distinctBy(key) else known
}

/** A [SelectPanel] that searches on GitHub. */
@Composable
internal fun <T> SearchPanel(
    title: String,
    search: RemoteSearch<T>,
    selected: List<T>,
    key: (T) -> Any?,
    onApply: (List<T>) -> Unit,
    onDismiss: () -> Unit,
    placeholder: String,
    emptyText: String,
    multiSelect: Boolean = true,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    val initial = remember { selected }
    val initialSet = remember { selected.toSet() }
    val items = remember(search.items, search.query.isBlank()) { panelItems(search.items, initial, search.query, key) }
    SelectPanel(
        title = title,
        items = items,
        selected = initialSet,
        onApply = { onApply(it.toList()) },
        onDismiss = onDismiss,
        searchText = { "" },
        multiSelect = multiSelect,
        loading = search.loading,
        placeholder = placeholder,
        emptyText = search.error ?: emptyText,
        onSearch = { search.query = it },
        footer = footer,
        itemContent = itemContent,
    )
}
