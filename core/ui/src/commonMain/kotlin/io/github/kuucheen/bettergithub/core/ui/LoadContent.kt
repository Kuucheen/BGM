package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubException

/** Explains [error] and offers what helps: trying again, signing in, or authorizing single sign-on. */
@Composable
fun ErrorState(error: GitHubException, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val (title, icon) = when (error) {
        is GitHubException.Network -> "You're offline" to Octicons.CloudOffline24
        is GitHubException.NotFound -> "Not found" to Octicons.Telescope24
        is GitHubException.Unauthorized -> "Please sign in" to Octicons.SignIn24
        is GitHubException.Forbidden -> "No access" to Octicons.Lock24
        is GitHubException.SsoRequired -> "Single sign-on required" to Octicons.ShieldLock24
        is GitHubException.RateLimited -> "Slow down" to Octicons.Clock24
        else -> "Something went wrong" to Octicons.Alert24
    }
    val description = buildString {
        append(error.message)
        if (error is GitHubException.Forbidden && error.missingScopes.isNotEmpty()) {
            append("\n\nThis needs a token with the scope ")
            append(error.missingScopes.joinToString(" or ") { "\"$it\"" })
            append('.')
        }
    }
    Blankslate(title, modifier, description, icon) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                error is GitHubException.SsoRequired && error.authorizeUrl != null ->
                    Button("Authorize", { navigator.openInBrowser(error.authorizeUrl!!) }, variant = ButtonVariant.Primary)
                error is GitHubException.Unauthorized || (error is GitHubException.Forbidden && error.missingScopes.isNotEmpty()) ->
                    Button("Sign in again", { navigator.navigate(Route.SignIn(addAccount = true)) }, variant = ButtonVariant.Primary)
            }
            Button("Try again", onRetry, leadingIcon = Octicons.Sync16)
        }
    }
}

/** Pull to refresh in Primer colors. [content] must be scrollable. */
@Composable
fun Refreshable(refreshing: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    // Background refreshes stay quiet; the indicator only answers to the user pulling.
    var pulled by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing) { if (!refreshing) pulled = false }
    PullToRefreshBox(
        isRefreshing = refreshing && pulled,
        onRefresh = {
            pulled = true
            onRefresh()
        },
        modifier = modifier.fillMaxSize(),
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = refreshing && pulled,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = PrimerTheme.colors.component.overlayBg,
                color = PrimerTheme.colors.foreground.accent,
            )
        },
    ) { content() }
}

/** Shows the placeholder, the error or the [content] of something that is loaded with a [Loader], with pull to refresh. */
@Composable
fun <T> LoadContent(
    loader: Loader<T>,
    modifier: Modifier = Modifier,
    placeholder: @Composable () -> Unit = { SkeletonList() },
    content: @Composable (T) -> Unit,
) {
    val state by loader.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> Box(modifier.fillMaxSize()) { placeholder() }
        is LoadState.Failed -> Box(modifier.fillMaxSize().verticalScroll(rememberScrollState())) { ErrorState(current.error, loader::refresh) }
        is LoadState.Loaded -> Refreshable(current.refreshing, loader::refresh, modifier) { content(current.value) }
    }
}

/**
 * A list that loads more while scrolling, with pull to refresh, placeholders, an empty state and errors.
 *
 * [header] entries scroll with the list and are visible in every state.
 */
@Composable
fun <T : Any> PagedList(
    pager: Pager<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(),
    dividers: Boolean = true,
    header: LazyListScope.() -> Unit = {},
    placeholder: @Composable () -> Unit = { SkeletonList() },
    empty: @Composable () -> Unit = { Blankslate("Nothing here yet") },
    itemContent: @Composable (T) -> Unit,
) {
    val state by pager.state.collectAsStateWithLifecycle()
    LoadMoreEffect(listState, pager)
    Refreshable(state.refreshing, { pager.refresh() }, modifier) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
            header()
            pagedItems(state, pager::retry, key, dividers, placeholder, empty, itemContent)
        }
    }
}

/** Loads the next page when the end of [listState] comes near. Only needed next to a hand-written [LazyColumn]. */
@Composable
fun LoadMoreEffect(listState: LazyListState, pager: Pager<*>) {
    val state = pager.state.collectAsStateWithLifecycle()
    LaunchedEffect(listState, pager) {
        snapshotFlow {
            val current = state.value
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            // A page that was just loaded only counts once it is laid out.
            val nearEnd = layout.totalItemsCount >= current.items.size && last >= layout.totalItemsCount - 6
            // The state is new after every page, so one that adds little or nothing to the list triggers the next one.
            current.takeIf { nearEnd && !it.loading }
        }.collect { if (it != null) pager.loadMore() }
    }
}

/** The entries of a [Pager] inside a hand-written [LazyColumn], followed by its loading, empty or error state. */
fun <T : Any> LazyListScope.pagedItems(
    state: PagerState<T>,
    onRetry: () -> Unit,
    key: (T) -> Any,
    dividers: Boolean = true,
    placeholder: @Composable () -> Unit = { SkeletonList() },
    empty: @Composable () -> Unit = { Blankslate("Nothing here yet") },
    itemContent: @Composable (T) -> Unit,
) {
    items(state.items.size, key = { savableKey(key(state.items[it])) }) { index ->
        itemContent(state.items[index])
        if (dividers) Divider()
    }
    val error = state.error
    when {
        error != null && state.items.isEmpty() -> item(key = "error") { ErrorState(error, onRetry) }
        error != null -> item(key = "error") {
            Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(error.message, Modifier.weight(1f), color = PrimerTheme.colors.foreground.muted)
                Button("Try again", onRetry)
            }
        }
        state.items.isEmpty() && state.loading -> item(key = "placeholder") { placeholder() }
        state.isEmpty -> item(key = "empty") { empty() }
        !state.endReached -> item(key = "more") {
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) { Spinner(size = 24.dp) }
        }
    }
}

/** Android only accepts keys of lists that it can save, and crashes with any other. */
private fun savableKey(key: Any): Any = if (key is String || key is Number) key else key.toString()
