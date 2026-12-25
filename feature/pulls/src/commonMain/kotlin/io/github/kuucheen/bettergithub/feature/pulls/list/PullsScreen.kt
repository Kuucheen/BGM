package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val DEFAULT_QUERY = "is:open"

/** The pull requests of a repository. */
@Composable
fun PullsScreen(repo: RepoId, initialQuery: String?) {
    val navigator = LocalNavigator.current
    val model = koinViewModel<PullListModel> { parametersOf("repo:$repo", initialQuery?.ifBlank { null } ?: DEFAULT_QUERY) }
    ShowMessages(model)
    RepoScaffold(
        repo = repo,
        tab = RepoTab.Pulls,
        menu = listOf(
            MenuItem("Labels", Octicons.Tag16) { navigator.navigate(Route.Labels(repo)) },
            MenuItem("Milestones", Octicons.Milestone16) { navigator.navigate(Route.Milestones(repo)) },
        ),
        floatingAction = {
            Button(
                "New pull request",
                { navigator.navigate(Route.NewPull(repo)) },
                variant = ButtonVariant.Primary,
                leadingIcon = Octicons.GitPullRequest16,
            )
        },
    ) { PullList(repo, model) }
}

@Composable
private fun PullList(repo: RepoId, model: PullListModel) {
    val query by model.query.collectAsStateWithLifecycle()
    val counts by model.counts.collectAsStateWithLifecycle()
    val github = koinInject<GitHubClient>()
    val filters = remember(repo, github) { RepoFilterSource(repo, github) }
    var opened by remember { mutableStateOf<RepoFilter?>(null) }
    PagedList(
        pager = model.pulls,
        key = { it.id },
        // The last entry has to be reachable below the floating button.
        contentPadding = PaddingValues(bottom = 80.dp),
        header = {
            item(key = "controls") {
                Column {
                    QueryField(query, model::setQuery, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
                    FilterBar {
                        RepoFilter.entries.forEach { filter ->
                            val chosen = query.chosen(filter)
                            FilterChip(filter.chipText(chosen), chosen.isNotEmpty(), { opened = filter })
                        }
                        OptionChip("Reviews", reviewOptions, query, model::setQuery)
                        OptionChip("Checks", statusOptions, query, model::setQuery)
                        OptionChip("Draft", draftOptions, query, model::setQuery)
                        SortChip(query, model::setQuery)
                    }
                    OpenClosedTabs(query.isOpen, counts, { model.setQuery(query.withOpen(it)) }, Modifier.padding(horizontal = 16.dp))
                    Divider()
                }
            }
        },
        empty = { NoPulls(query, onReset = { model.setQuery(SearchQuery.parse(DEFAULT_QUERY)) }) },
    ) { pull -> PullRow(pull, onLabelClick = { label -> model.setQuery(query + "label:${label.quotedIfNeeded()}") }) }
    opened?.let { RepoFilterPanel(it, filters, query, model::setQuery, onDismiss = { opened = null }) }
}

private fun RepoFilter.chipText(chosen: Set<String>): String = when (chosen.size) {
    0 -> title
    1 -> chosen.single().ifEmpty { noneTitle ?: title }
    else -> "$title (${chosen.size})"
}

private fun String.quotedIfNeeded() = if (any { it.isWhitespace() }) "\"$this\"" else this
