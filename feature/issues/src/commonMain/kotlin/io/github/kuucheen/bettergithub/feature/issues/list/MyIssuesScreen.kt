package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.WorkFilter
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.Organization
import io.github.kuucheen.bettergithub.core.network.graphql.type.Repository
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val WORK_TABS = listOf(WorkFilter.Assigned, WorkFilter.Created, WorkFilter.Mentioned, WorkFilter.Involved)

/** A qualifier that narrows the list down to where issues are, and how to find its values. */
private enum class PlaceFilter(val key: String, val title: String, val load: suspend GitHubClient.(String?) -> List<FilterOption>) {
    Repository("repo", "Repository", { myRepositories(it) }),
    Organization("org", "Organization", { myOrganizations(it) }),
}

/** The viewer's issues in all repositories, like github.com/issues. */
@Composable
fun MyIssuesScreen(work: WorkFilter) {
    val start = remember(work) { IssueListStart(null, IssueQuery.forWork(work)) }
    val model = koinViewModel<IssueListModel> { parametersOf(start) }
    val navigator = LocalNavigator.current
    val query by model.query.collectAsStateWithLifecycle()
    val counts by model.counts.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar("Issues", onBack = navigator::back, divider = false)
        UnderlineNav(
            tabs = WORK_TABS.map { NavTab(it.name) },
            selectedIndex = WORK_TABS.indexOf(query.work),
            onSelect = { model.filter(query.withWork(WORK_TABS[it])) },
        )
        IssueList(model, showRepo = true) {
            item(key = "search") { IssueSearchField(model) }
            item(key = "filters") { PlaceFilterBar(query, model::filter) }
            item(key = "state") {
                IssueStateRow(query, counts, model::filter)
                Divider()
            }
        }
    }
}

@Composable
private fun PlaceFilterBar(query: IssueQuery, onChange: (IssueQuery) -> Unit) {
    var open by remember { mutableStateOf<PlaceFilter?>(null) }
    FilterBar {
        val default = IssueQuery.forWork(query.work ?: WorkFilter.Assigned)
        ResetChip(isVisible = query != default) { onChange(default) }
        PlaceFilter.entries.forEach { filter ->
            val values = query.values(filter.key)
            FilterChip(chipText(filter.title, values), active = values.isNotEmpty(), onClick = { open = filter })
        }
    }
    open?.let { filter ->
        FilterPanel(
            title = "Filter by ${filter.title.lowercase()}",
            selected = query.values(filter.key),
            onApply = { onChange(query.with(filter.key, it.orEmpty())) },
            onDismiss = { open = null },
            load = filter.load,
        )
    }
}
