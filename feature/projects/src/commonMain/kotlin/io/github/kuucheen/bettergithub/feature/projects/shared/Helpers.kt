package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** What GitHub found, and whether it is still looking. */
internal class SearchResults<T>(val items: List<T>, val loading: Boolean, val error: String?)

/** Searches whenever the user pauses typing [query]. */
@Composable
internal fun <T> rememberSearch(query: String, vararg keys: Any?, search: suspend GitHubClient.(String) -> List<T>): SearchResults<T> {
    val github = koinInject<GitHubClient>()
    var results by remember(*keys) { mutableStateOf(SearchResults<T>(emptyList(), loading = true, error = null)) }
    LaunchedEffect(query, *keys) {
        results = SearchResults(results.items, loading = true, error = null)
        if (query.isNotEmpty()) delay(TYPING_PAUSE_MILLIS)
        results = try {
            SearchResults(github.search(query.trim()), loading = false, error = null)
        } catch (e: GitHubException) {
            SearchResults(emptyList(), loading = false, error = e.message)
        }
    }
    return results
}

private const val TYPING_PAUSE_MILLIS = 250L
