package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** The search in GitHub's syntax. It follows the filters below it, and changes them when the user submits another text. */
@Composable
fun QueryField(query: SearchQuery, onQueryChange: (SearchQuery) -> Unit, modifier: Modifier = Modifier) {
    var text by remember(query) { mutableStateOf("$query") }
    SearchInput(
        query = text,
        onQueryChange = {
            text = it
            // The clear button leaves nothing to submit.
            if (it.isEmpty()) onQueryChange(SearchQuery(emptyList()))
        },
        modifier = modifier,
        placeholder = "Search all pull requests",
        onSearch = { onQueryChange(SearchQuery.parse(text)) },
    )
}

/** GitHub's `48 Open  11,466 Closed` above lists. */
@Composable
fun OpenClosedTabs(isOpen: Boolean?, counts: PullCounts?, onSelect: (open: Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        StateTab("Open", counts?.open, Octicons.GitPullRequest16, isOpen == true) { onSelect(true) }
        StateTab("Closed", counts?.closed, Octicons.Check16, isOpen == false) { onSelect(false) }
    }
}

@Composable
private fun StateTab(title: String, count: Int?, icon: ImageVector, isSelected: Boolean, onClick: () -> Unit) {
    val color = if (isSelected) PrimerTheme.colors.foreground.default else PrimerTheme.colors.foreground.muted
    Row(
        modifier = Modifier
            .clip(PrimerShape)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = isSelected }
            .heightIn(min = 44.dp)
            .padding(end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Octicon(icon, null, tint = color)
        Text(
            listOfNotNull(count?.let(::formatNumber), title).joinToString(" "),
            style = PrimerTheme.typography.button,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
            maxLines = 1,
        )
    }
}

/** A chip for a filter with fixed [options]. Choosing the active one again removes it. */
@Composable
fun OptionChip(title: String, options: List<FilterOption>, query: SearchQuery, onQueryChange: (SearchQuery) -> Unit) {
    val active = query.selected(options)
    val items = options.map { option ->
        MenuItem(option.title, selected = option == active) { onQueryChange(query.select(options, option.takeIf { it != active })) }
    }
    ActionMenu(items) { open -> FilterChip(active?.title ?: title, active != null, open) }
}

@Composable
fun SortChip(query: SearchQuery, onQueryChange: (SearchQuery) -> Unit) = OptionChip("Sort", sortOptions, query, onQueryChange)

/** Shown when no pull request matches, with a way out if filters are the reason. */
@Composable
fun NoPulls(query: SearchQuery, onReset: () -> Unit) {
    val isFiltered = query.terms.any { it != "is:open" && it != "is:pr" }
    Blankslate(
        title = if (isFiltered) "No results matched your search." else "There aren't any open pull requests.",
        icon = Octicons.GitPullRequest24,
        action = if (isFiltered) { { Button("Clear current search query, filters, and sorts", onReset) } } else null,
    )
}
