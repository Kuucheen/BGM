package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.parseHexColor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** Lets the user choose from what [source] finds, and applies that to the [query]. */
@Composable
fun RepoFilterPanel(
    filter: RepoFilter,
    source: RepoFilterSource,
    query: SearchQuery,
    onQueryChange: (SearchQuery) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    var choices by remember { mutableStateOf<List<RepoFilterChoice>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(filter, search) {
        if (search.isNotEmpty()) delay(300.milliseconds)
        try {
            choices = source.choices(filter, search)
            error = null
        } catch (e: GitHubException) {
            error = e.message
            choices = emptyList()
        }
    }
    val chosen = remember(query, filter) { query.chosen(filter) }
    val found = choices.orEmpty()
    val missing = if (search.isEmpty()) chosen.filter { value -> value.isNotEmpty() && found.none { it.value == value } } else emptyList()
    val items = missing.map { RepoFilterChoice(it, it) } + found
    // Items of the first page are not known before it has loaded, so the selection has to wait for them.
    key(choices == null) {
        SelectPanel(
            title = "Filter by ${filter.title.lowercase()}",
            items = items,
            selected = items.filter { it.value in chosen }.toSet(),
            onApply = { selected -> onQueryChange(query.choose(filter, selected.map { it.value }.toSet())) },
            onDismiss = onDismiss,
            searchText = { it.title + " " + it.value + " " + it.description.orEmpty() },
            multiSelect = filter.multiSelect,
            loading = choices == null,
            emptyText = error ?: "Nothing matches",
            onSearch = { search = it },
        ) { RepoFilterRow(it) }
    }
}

@Composable
private fun RepoFilterRow(choice: RepoFilterChoice) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (choice.avatarUrl != null) Avatar(choice.avatarUrl, null)
        if (choice.color != null) ColorDot(choice.color)
        Column {
            Text(choice.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (choice.description != null) {
                Text(
                    choice.description,
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ColorDot(color: String) {
    Box(Modifier.size(14.dp).background(parseHexColor(color) ?: PrimerTheme.colors.background.neutralEmphasis, CircleShape))
}
