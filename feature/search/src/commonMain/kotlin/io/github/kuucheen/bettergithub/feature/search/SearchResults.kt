package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.feature.search.query.SearchFilter
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.filtersFor
import io.github.kuucheen.bettergithub.feature.search.query.problemsOf
import io.github.kuucheen.bettergithub.feature.search.results.SearchResult

@Composable
fun SearchResults(search: ActiveSearch, model: SearchModel, results: SaveableStateHolder, onEdit: (SearchQuery) -> Unit) {
    val counts by model.counts.collectAsStateWithLifecycle()
    val today = rememberToday()
    val filters = remember(search.type, today) { filtersFor(search.type, today) }
    Column(Modifier.fillMaxSize()) {
        UnderlineNav(
            tabs = SearchType.entries.map { NavTab(it.title, count = counts[it]) },
            selectedIndex = search.type.ordinal,
            onSelect = { model.show(SearchType.entries[it]) },
        )
        // Each type keeps its own filters' scroll position and place in the results while editing or switching tabs.
        results.SaveableStateProvider(search.type.name) {
            FilterChips(filters, search.query, onChange = { if (it.isBlank) onEdit(it) else model.search(it, search.type) })
            ResultList(search, filters, model, onEdit)
        }
    }
}

@Composable
private fun ResultList(search: ActiveSearch, filters: List<SearchFilter>, model: SearchModel, onEdit: (SearchQuery) -> Unit) {
    val state by search.results.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val isCode = search.type == SearchType.Code
    LoadMoreEffect(listState, search.results)
    Refreshable(state.refreshing, { search.results.refresh() }) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 16.dp)) {
            if (isCode) item(key = "code-limits") { CodeSearchLimits(search.query) }
            val error = state.error
            if (error is GitHubException.Validation && !error.isInternal && state.items.isEmpty()) {
                item(key = "invalid") { InvalidSearch(search.query, error.message) { onEdit(search.query) } }
            } else {
                pagedItems(
                    state = state,
                    onRetry = search.results::retry,
                    key = SearchResult::key,
                    dividers = !isCode,
                    empty = { NoResults(search, filters, model) { onEdit(search.query) } },
                ) { ResultRow(it, model) }
            }
        }
    }
}

/** GitHub reports its own failures in the same way as mistakes in the search. */
private val GitHubException.Validation.isInternal get() = message.startsWith("Something went wrong")

@Composable
private fun InvalidSearch(query: SearchQuery, message: String, onEdit: () -> Unit) {
    // GitHub's own message only repeats that something is wrong when the app can say what it is.
    val description = problemsOf(query).ifEmpty { listOf(message.removePrefix("Validation Failed\n")) }.joinToString("\n")
    Blankslate("GitHub doesn't understand this search", description = description, icon = Octicons.Alert24) {
        Button("Edit search", onEdit, leadingIcon = Octicons.Pencil16)
    }
}

/** Explains why nothing was found and offers what may help. */
@Composable
private fun NoResults(search: ActiveSearch, filters: List<SearchFilter>, model: SearchModel, onEdit: () -> Unit) {
    val counts by model.counts.collectAsStateWithLifecycle()
    val problems = remember(search) { problemsOf(search.query) }
    val withoutFilters = filters.fold(search.query) { query, filter -> filter.clear(query) }
    val otherType = counts.filterKeys { it != search.type }.maxByOrNull { it.value }?.takeIf { it.value > 0 }
    Blankslate(
        title = if (problems.isEmpty()) "No ${search.type.title.lowercase()} found" else "GitHub doesn't understand this search",
        description = problems.ifEmpty { listOf("Nothing matches “${search.query}”.") }.joinToString("\n"),
        icon = if (problems.isEmpty()) Octicons.Search24 else Octicons.Alert24,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (problems.isNotEmpty() || otherType == null) Button("Edit search", onEdit, leadingIcon = Octicons.Pencil16)
            if (otherType != null) {
                val (type, count) = otherType
                Button("Show ${formatNumber(count)} ${type.title.lowercase()}", { model.show(type) }, variant = ButtonVariant.Primary)
            }
            if (withoutFilters != search.query && !withoutFilters.isBlank) {
                Button("Remove all filters", { model.search(withoutFilters, search.type) }, leadingIcon = Octicons.FilterRemove16)
            }
        }
    }
}

/** The API has a simpler code search than the website, which is easy to mistake for missing results. */
@Composable
private fun CodeSearchLimits(query: SearchQuery) {
    val navigator = LocalNavigator.current
    ExternalNote(
        text = "Regular expressions and symbols only work on github.com.",
        link = "Search there",
        onClick = { navigator.webUrl(Route.Search("$query"))?.let { navigator.openInBrowser("$it&type=code") } },
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
    )
}
