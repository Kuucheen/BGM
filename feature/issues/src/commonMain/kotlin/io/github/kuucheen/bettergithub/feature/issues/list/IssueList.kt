package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.icon

/** The issues of [model] below the [header], with quick actions after a long press and choosing several at once. */
@Composable
internal fun IssueList(model: IssueListModel, showRepo: Boolean, modifier: Modifier = Modifier, header: LazyListScope.() -> Unit) {
    val navigator = LocalNavigator.current
    val query by model.query.collectAsStateWithLifecycle()
    val state by model.issues.state.collectAsStateWithLifecycle()
    val selection by model.selection.collectAsStateWithLifecycle()
    var pressed by remember { mutableStateOf<IssueItem?>(null) }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selection.isNotEmpty(),
        onBackCompleted = model::clearSelection,
    )
    Column(modifier) {
        PagedList(
            pager = model.issues,
            key = { it.id },
            modifier = Modifier.weight(1f),
            header = header,
            empty = { NoIssues(query) },
        ) { issue ->
            val selecting = selection.isNotEmpty()
            IssueRow(
                issue = issue,
                onClick = { if (selecting) model.toggleSelected(issue) else navigator.navigate(issue.subject.route) },
                onLongClick = { if (selecting) model.toggleSelected(issue) else pressed = issue },
                showRepo = showRepo,
                selected = if (selecting) issue.id in selection else null,
                onLabelClick = { model.filter(query.with(IssueFilter.Label, query.values(IssueFilter.Label) + it)) },
            )
        }
        if (selection.isNotEmpty()) SelectionBar(state.items.filter { it.id in selection }, model)
    }
    pressed?.let { issue -> IssueActionsSheet(issue, model, onSelect = { model.toggleSelected(issue) }, onDismiss = { pressed = null }) }
}

@Composable
private fun NoIssues(query: IssueQuery) = Blankslate(
    title = if (query.isOpen == true) "There aren't any open issues" else "No results",
    description = "Nothing matches your search. Try fewer or different filters.",
    icon = Octicons.IssueOpened24,
)
