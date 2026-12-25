package io.github.kuucheen.bettergithub.feature.actions.runs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.actions.api.Actor
import io.github.kuucheen.bettergithub.feature.actions.api.RunFilter
import io.github.kuucheen.bettergithub.feature.actions.api.RunState
import io.github.kuucheen.bettergithub.feature.actions.shared.BranchPanel
import io.github.kuucheen.bettergithub.feature.actions.shared.RunStateIcon
import kotlinx.coroutines.flow.mapNotNull

private enum class FilterKind { Event, Status, Branch, Actor }

@Composable
fun RunFilterBar(model: ActionsModel, defaultBranch: String?) {
    val filter by model.filter.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<FilterKind?>(null) }
    FilterBar {
        FilterChip(filter.event ?: "Event", filter.event != null, { open = FilterKind.Event })
        FilterChip(filter.status?.let { statusFilterState(it).title } ?: "Status", filter.status != null, { open = FilterKind.Status })
        FilterChip(filter.branch ?: "Branch", filter.branch != null, { open = FilterKind.Branch })
        FilterChip(filter.actor ?: "Actor", filter.actor != null, { open = FilterKind.Actor })
        if (filter.isActive) {
            FilterChip("Clear", false, { model.show(RunFilter(filter.workflowId)) }, icon = Octicons.X16, dropdown = false)
        }
    }
    val close = { open = null }
    val reset: (Boolean, RunFilter) -> (@Composable () -> Unit)? = { isSet, without ->
        if (isSet) { { ResetButton { model.show(without); close() } } } else null
    }
    when (open) {
        FilterKind.Event -> SelectPanel(
            title = "Filter by event",
            items = RUN_EVENTS,
            selected = setOfNotNull(filter.event),
            onApply = { model.show(filter.copy(event = it.first())) },
            onDismiss = close,
            searchText = { it },
            multiSelect = false,
            footer = reset(filter.event != null, filter.copy(event = null)),
        ) { Text(it) }
        FilterKind.Status -> SelectPanel(
            title = "Filter by status",
            items = RUN_STATUSES,
            selected = setOfNotNull(filter.status),
            onApply = { model.show(filter.copy(status = it.first())) },
            onDismiss = close,
            searchText = { statusFilterState(it).title },
            multiSelect = false,
            footer = reset(filter.status != null, filter.copy(status = null)),
        ) { StatusChoice(statusFilterState(it)) }
        FilterKind.Branch -> BranchPanel(
            model.branches,
            filter.branch,
            onSelect = { model.show(filter.copy(branch = it)) },
            onDismiss = close,
            first = defaultBranch,
            footer = reset(filter.branch != null, filter.copy(branch = null)),
        )
        FilterKind.Actor -> ActorPanel(model, filter, close, reset(filter.actor != null, filter.copy(actor = null)))
        null -> Unit
    }
}

@Composable
private fun StatusChoice(state: RunState) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        RunStateIcon(state)
        Text(state.title)
    }
}

@Composable
private fun ResetButton(onClick: () -> Unit) {
    Button("Clear filter", onClick, Modifier.fillMaxWidth().padding(16.dp))
}

/** Offers people who show up in the list first, because bots can't be found by searching. */
@Composable
private fun ActorPanel(model: ActionsModel, filter: RunFilter, onDismiss: () -> Unit, footer: (@Composable () -> Unit)?) {
    val runs by model.runs.state.collectAsStateWithLifecycle()
    val found by model.people.results.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(model) { model.people.search("") }
    val seen = runs.items.mapNotNull { it.actor }.distinct().filter { it.login.contains(query.trim(), ignoreCase = true) }
    val people = (seen + found.orEmpty().map { Actor(it.login, it.avatarUrl) } + listOfNotNull(
        query.trim().ifEmpty { null }?.let { Actor(it) },
    ))
        .distinctBy { it.login.lowercase() }
    SelectPanel(
        title = "Filter by actor",
        items = people,
        selected = people.filter { it.login == filter.actor }.toSet(),
        onApply = { model.show(filter.copy(actor = it.first().login)) },
        onDismiss = onDismiss,
        searchText = { it.login },
        multiSelect = false,
        placeholder = "Find a user",
        onSearch = {
            query = it
            model.people.search(it)
        },
        footer = footer,
    ) { actor ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(actor.avatarUrl, null, square = actor.isBot)
            Text(actor.login, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
