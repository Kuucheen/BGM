package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.WorkFilter
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val DEFAULT_QUERY = "is:open archived:false"

private val WorkFilter.tabTitle: String
    get() = when (this) {
        WorkFilter.Created -> "Created"
        WorkFilter.Assigned -> "Assigned"
        WorkFilter.Mentioned -> "Mentioned"
        WorkFilter.ReviewRequested -> "Review requests"
        WorkFilter.Involved -> "Involved"
    }

private val WorkFilter.scope: String
    get() = when (this) {
        WorkFilter.Created -> "author:@me"
        WorkFilter.Assigned -> "assignee:@me"
        WorkFilter.Mentioned -> "mentions:@me"
        WorkFilter.ReviewRequested -> "review-requested:@me"
        WorkFilter.Involved -> "involves:@me"
    }

/** The user's own pull requests across all repositories. */
@Composable
fun MyPullsScreen(initialFilter: WorkFilter) {
    val navigator = LocalNavigator.current
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Pull requests", onBack = navigator::back, divider = false)
        UnderlineNav(WorkFilter.entries.map { NavTab(it.tabTitle) }, filter.ordinal, { filter = WorkFilter.entries[it] })
        val model = koinViewModel<PullListModel>(key = filter.name) { parametersOf(filter.scope, DEFAULT_QUERY) }
        ShowMessages(model)
        key(filter) { MyPullList(model) }
    }
}

@Composable
private fun MyPullList(model: PullListModel) {
    val query by model.query.collectAsStateWithLifecycle()
    val counts by model.counts.collectAsStateWithLifecycle()
    PagedList(
        pager = model.pulls,
        key = { it.id },
        header = {
            item(key = "controls") {
                Column {
                    QueryField(query, model::setQuery, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
                    Row(Modifier.padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        OpenClosedTabs(query.isOpen, counts, { model.setQuery(query.withOpen(it)) }, Modifier.weight(1f))
                        SortChip(query, model::setQuery)
                    }
                    Divider()
                }
            }
        },
        empty = { NoPulls(query, onReset = { model.setQuery(SearchQuery.parse(DEFAULT_QUERY)) }) },
    ) { pull -> PullRow(pull, showRepo = true) }
}
