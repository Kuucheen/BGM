package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.icon
import io.github.kuucheen.bettergithub.feature.issues.OpenClosedTabs

/** The search field above a list of issues. It accepts everything GitHub's search understands. */
@Composable
internal fun IssueSearchField(model: IssueListModel, modifier: Modifier = Modifier) {
    val text by model.text.collectAsStateWithLifecycle()
    SearchInput(
        query = text,
        onQueryChange = model::type,
        modifier = modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
        placeholder = "Search issues",
        onSearch = { model.filter(IssueQuery.parse(text)) },
    )
}

/** Buttons for the filters github.com has above the issues of a repository. */
@Composable
internal fun RepoFilterBar(repo: RepoId, query: IssueQuery, onChange: (IssueQuery) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf<IssueFilter?>(null) }
    FilterBar(modifier) {
        ResetChip(isVisible = query != IssueQuery.Default) { onChange(IssueQuery.Default) }
        IssueFilter.entries.forEach { filter ->
            val values = query.values(filter)
            val text = chipText(filter.title, if (query.isNone(filter)) setOf("none") else values)
            FilterChip(text, active = values.isNotEmpty() || query.isNone(filter), onClick = { open = filter })
        }
    }
    open?.let { filter ->
        FilterPanel(
            title = "Filter by ${filter.title.lowercase()}",
            selected = query.values(filter),
            onApply = { values -> onChange(if (values == null) query.withNone(filter) else query.with(filter, values)) },
            onDismiss = { open = null },
            multiSelect = filter == IssueFilter.Label,
            noneText = filter.noneText,
            noneSelected = query.isNone(filter),
        ) { search -> filterOptions(filter, repo, search) }
    }
}

/** Removes all filters. */
@Composable
internal fun ResetChip(isVisible: Boolean, onClick: () -> Unit) {
    if (isVisible) FilterChip("Clear", active = false, onClick = onClick, icon = Octicons.X16, dropdown = false)
}

/** `Labels`, `Labels: bug` or `Labels: bug +2`. */
internal fun chipText(title: String, values: Set<String>): String = when (values.size) {
    0 -> title
    1 -> "$title: ${values.first()}"
    else -> "$title: ${values.first()} +${values.size - 1}"
}

/** Open and closed with their counts, and the order of the list. */
@Composable
internal fun IssueStateRow(query: IssueQuery, counts: IssueCounts?, onChange: (IssueQuery) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        OpenClosedTabs(query.isOpen, counts?.open, counts?.closed, { onChange(query.withState(it)) }, Modifier.weight(1f, fill = false))
        ActionMenu(sortMenu(query, onChange)) { open ->
            Button(
                query.sort.shortTitle,
                open,
                variant = ButtonVariant.Invisible,
                leadingIcon = if (query.descending) Octicons.SortDesc16 else Octicons.SortAsc16,
            )
        }
    }
}

private fun sortMenu(query: IssueQuery, onChange: (IssueQuery) -> Unit): List<MenuItem> {
    val sorts = IssueSort.entries.map { MenuItem(it.title, selected = it == query.sort) { onChange(query.sortedBy(it, query.descending)) } }
    val isTime = query.sort == IssueSort.Created || query.sort == IssueSort.Updated
    return sorts + listOf(
        MenuItem(if (isTime) "Newest" else "Most", Octicons.SortDesc16, selected = query.descending, startsGroup = true) {
            onChange(query.sortedBy(query.sort, descending = true))
        },
        MenuItem(if (isTime) "Oldest" else "Least", Octicons.SortAsc16, selected = !query.descending) {
            onChange(query.sortedBy(query.sort, descending = false))
        },
    )
}

/** The name of the order on its button, where space is short. */
private val IssueSort.shortTitle: String
    get() = when (this) {
        IssueSort.Created -> "Created"
        IssueSort.Updated -> "Updated"
        IssueSort.Comments -> "Comments"
        IssueSort.Reactions -> "Reactions"
        else -> title.substringBefore(' ')
    }
