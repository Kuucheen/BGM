package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.feature.search.query.FilterInput
import io.github.kuucheen.bettergithub.feature.search.query.SearchFilter
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.languages
import io.github.kuucheen.bettergithub.feature.search.query.problemsOf
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel

private const val MAX_CHIP_LENGTH = 24

internal fun today(): LocalDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date

@Composable
fun rememberToday(): LocalDate = remember { today() }

val SearchType.title: String
    get() = when (this) {
        SearchType.PullRequests -> "Pull requests"
        SearchType.Users -> "People"
        else -> name
    }

val SearchType.icon: ImageVector
    get() = when (this) {
        SearchType.Repositories -> Octicons.Repo16
        SearchType.Code -> Octicons.Code16
        SearchType.Issues -> Octicons.IssueOpened16
        SearchType.PullRequests -> Octicons.GitPullRequest16
        SearchType.Discussions -> Octicons.CommentDiscussion16
        SearchType.Users -> Octicons.Person16
        SearchType.Organizations -> Octicons.Organization16
        SearchType.Commits -> Octicons.GitCommit16
        SearchType.Topics -> Octicons.Hash16
    }

/** The filters as chips. Each shows what is chosen for it in [query] and opens a sheet for changing that. */
@Composable
fun FilterChips(filters: List<SearchFilter>, query: SearchQuery, onChange: (SearchQuery) -> Unit, modifier: Modifier = Modifier) {
    var openTitle by rememberSaveable { mutableStateOf<String?>(null) }
    // Used filters come first, where they can be seen and removed without scrolling.
    val (used, unused) = filters.partition { it.describe(query) != null }
    FilterBar(modifier) {
        if (used.size > 1) {
            IconButton(Octicons.FilterRemove16, "Clear all filters", { onChange(used.fold(query) { rest, filter -> filter.clear(rest) }) }, iconSize = 16.dp)
        }
        (used + unused).forEach { filter ->
            val value = filter.describe(query)?.let { if (it.length > MAX_CHIP_LENGTH) it.take(MAX_CHIP_LENGTH - 1) + "…" else it }
            FilterChip(if (value == null) filter.title else "${filter.title}: $value", active = value != null, onClick = { openTitle = filter.title })
        }
    }
    filters.firstOrNull { it.title == openTitle }?.let { filter ->
        FilterSheet(
            filter = filter,
            query = query,
            onChange = {
                openTitle = null
                if (it != query) onChange(it)
            },
            onDismiss = { openTitle = null },
        )
    }
}

@Composable
private fun FilterSheet(filter: SearchFilter, query: SearchQuery, onChange: (SearchQuery) -> Unit, onDismiss: () -> Unit) {
    val current = filter.describe(query)
    val selected = filter.selectedOption(query)
    val hasInput = filter.input != FilterInput.None
    var text by rememberSaveable { mutableStateOf(if (selected == null && hasInput) current.orEmpty() else "") }
    val problem = if (hasInput && text.isNotBlank()) problemsOf(filter.select(SearchQuery(), text)).firstOrNull() else null
    fun apply(value: String) = onChange(filter.select(query, value))
    BottomSheet(onDismiss, title = filter.title, scrollable = !hasInput) {
        if (hasInput) {
            Column(Modifier.padding(16.dp)) {
                TextInput(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = filter.input.placeholder,
                    isError = problem != null,
                    onSubmit = { if (text.isNotBlank() && problem == null) apply(text) },
                )
                if (problem != null) {
                    Text(problem, Modifier.padding(top = 6.dp), style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.danger)
                }
            }
            Divider()
            LazyColumn(Modifier.fillMaxHeight(if (filter.options.isEmpty() && filter.input == FilterInput.Text) 0.25f else 0.7f)) {
                item(key = "any") { AnyOption(current) { onChange(filter.clear(query)) } }
                if (text.isNotBlank() && text != current && problem == null) item(key = "typed") { Option("Use “${text.trim()}”", selected = false) { apply(text) } }
                items(filter.options, key = { it.title }) { option -> Option(option.title, option == selected) { onChange(filter.select(query, option)) } }
                inputSuggestions(filter.input, text, current, ::apply)
            }
        } else {
            AnyOption(current) { onChange(filter.clear(query)) }
            filter.options.forEach { option -> Option(option.title, option == selected) { onChange(filter.select(query, option)) } }
        }
    }
}

private fun LazyListScope.inputSuggestions(input: FilterInput, text: String, current: String?, onPick: (String) -> Unit) = when (input) {
    FilterInput.Language -> {
        val matching = if (text == current) languages else languages.filter { it.contains(text.trim(), ignoreCase = true) }
        items(matching, key = { "language:$it" }) { language -> Option(language, language.equals(current, ignoreCase = true)) { onPick(language) } }
    }
    FilterInput.Person, FilterInput.Owner, FilterInput.Repository -> item(key = "found") {
        Found(text, input == FilterInput.Repository, onPick)
    }
    else -> Unit
}

@Composable
private fun Found(text: String, repositories: Boolean, onPick: (String) -> Unit, model: SuggestionsModel = koinViewModel(key = "filter")) {
    val found by model.suggestions.collectAsStateWithLifecycle()
    LaunchedEffect(text) { model.setText(text) }
    Column {
        if (repositories) {
            found.repositories.forEach { RepositorySuggestion(it) { onPick("${it.repo}") } }
        } else {
            found.people.forEach { PersonSuggestion(it) { onPick(it.login) } }
        }
    }
}

@Composable
private fun AnyOption(current: String?, onClick: () -> Unit) = Option("Any", selected = current == null, onClick)

@Composable
private fun Option(title: String, selected: Boolean, onClick: () -> Unit) {
    ActionListItem(
        text = title,
        selected = selected,
        onClick = onClick,
        trailing = if (selected) ({ Octicon(Octicons.Check16, "Selected", tint = PrimerTheme.colors.foreground.accent) }) else null,
    )
}
