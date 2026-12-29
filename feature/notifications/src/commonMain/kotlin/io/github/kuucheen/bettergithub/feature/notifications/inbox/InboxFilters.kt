package io.github.kuucheen.bettergithub.feature.notifications.inbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.Reason
import io.github.kuucheen.bettergithub.feature.notifications.SubjectType

private enum class Panel { Filters, Reason, Repository, Type }

/** The row of filters above the list. Everything here only changes the query, which can also be typed. */
@Composable
internal fun InboxFilterBar(state: InboxState, customFilters: List<CustomFilter>, model: InboxModel, modifier: Modifier = Modifier) {
    var panel by remember { mutableStateOf<Panel?>(null) }
    var edited by remember { mutableStateOf<EditedFilter?>(null) }
    val query = state.filter.query
    val current = (defaultFilters + customFilters).firstOrNull { InboxQuery.parse(it.query) == query }
    val label = current?.name ?: query.otherTerms()
    FilterBar(modifier) {
        if (!query.isEmpty) {
            IconButton(Octicons.FilterRemove16, "Clear filters", { model.setQuery(InboxQuery()) }, iconSize = 16.dp)
        }
        if (state.filter.view == InboxView.Inbox) {
            FilterChip("Unread", state.filter.unreadOnly, { model.setUnreadOnly(!state.filter.unreadOnly) }, dropdown = false)
        }
        FilterChip(label ?: "Filters", label != null, { panel = Panel.Filters }, icon = Octicons.Filter16)
        val reasons = Reason.entries.filter { query.has("reason", it.queryName) }.map { it.title }
        FilterChip(chipText("Reason", reasons), reasons.isNotEmpty(), { panel = Panel.Reason })
        val repos = query.values("repo")
        FilterChip(chipText("Repository", repos.map { it.substringAfter('/') }), repos.isNotEmpty(), { panel = Panel.Repository })
        val types = SubjectType.entries.filter { it.isIn(query) }.map { it.title }
        FilterChip(chipText("Type", types), types.isNotEmpty(), { panel = Panel.Type })
        GroupingChip(state.filter.grouping, model::setGrouping)
    }
    val close = { panel = null }
    when (panel) {
        Panel.Filters -> FiltersSheet(state, customFilters, current, model, onEdit = { edited = it }, onDismiss = close)
        Panel.Reason -> CountedPanel(
            title = "Reason",
            items = Reason.entries,
            selected = Reason.entries.filter { query.has("reason", it.queryName) }.toSet(),
            threads = state.loaded,
            valueOf = { it.reason },
            name = { it.title },
            onApply = { chosen -> model.setQuery(query.with("reason", chosen.map { it.queryName })) },
            onDismiss = close,
        )
        Panel.Repository -> CountedPanel(
            title = "Repository",
            items = (query.values("repo") + state.loaded.map { it.repository.fullName }).distinct(),
            selected = query.values("repo").toSet(),
            threads = state.loaded,
            valueOf = { it.repository.fullName },
            name = { it },
            onApply = { chosen -> model.setQuery(query.with("repo", chosen)) },
            onDismiss = close,
        )
        Panel.Type -> CountedPanel(
            title = "Type",
            items = SubjectType.entries - SubjectType.Other,
            selected = SubjectType.entries.filter { it.isIn(query) }.toSet(),
            threads = state.loaded,
            valueOf = { it.type },
            name = { it.title },
            onApply = { chosen -> model.setQuery(query.with("is", chosen.map { it.queryNames.first() }, among = SubjectType.allQueryNames)) },
            onDismiss = close,
        )
        null -> Unit
    }
    edited?.let { FilterDialog(it, model, onDismiss = { edited = null }) }
}

/** Terms without their own filter chip or tab still need to be visible when search is closed. */
internal fun InboxQuery.otherTerms(): String? {
    val text = terms.filterNot { term ->
        !term.excluded && when (term.qualifier) {
            "repo" -> true
            "reason" -> Reason.entries.any { it.queryName == term.value }
            "is" -> term.value in InboxQuery.views || term.value in SubjectType.allQueryNames
            else -> false
        }
    }.joinToString(" ")
    return when {
        text.isEmpty() -> null
        text.length > 24 -> text.take(23) + "…"
        else -> text
    }
}

private fun chipText(name: String, chosen: List<String>) = when (chosen.size) {
    0 -> name
    1 -> chosen.single()
    else -> "$name (${chosen.size})"
}

private fun SubjectType.isIn(query: InboxQuery) = queryNames.any { query.has("is", it) }

@Composable
private fun GroupingChip(grouping: Grouping, onChange: (Grouping) -> Unit) {
    val items = Grouping.entries.map { MenuItem(it.title, selected = it == grouping, onClick = { onChange(it) }) }
    ActionMenu(items) { open -> FilterChip("Group by: ${grouping.title}", false, open) }
}

/** A picker that says how many of the loaded [threads] have each value. */
@Composable
private fun <T> CountedPanel(
    title: String,
    items: List<T>,
    selected: Set<T>,
    threads: List<NotificationThread>,
    valueOf: (NotificationThread) -> T,
    name: (T) -> String,
    onApply: (Set<T>) -> Unit,
    onDismiss: () -> Unit,
) {
    val counts = remember(threads) { threads.groupingBy(valueOf).eachCount() }
    val sorted = remember(items, counts) { items.sortedByDescending { counts[it] ?: 0 } }
    SelectPanel(title, sorted, selected, onApply, onDismiss, name) { item ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(name(item), Modifier.weight(1f))
            counts[item]?.let { CounterLabel(it) }
        }
    }
}

@Composable
private fun FiltersSheet(
    state: InboxState,
    customFilters: List<CustomFilter>,
    current: CustomFilter?,
    model: InboxModel,
    onEdit: (EditedFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    fun choose(filter: CustomFilter) {
        onDismiss()
        model.setQuery(if (filter == current) InboxQuery() else InboxQuery.parse(filter.query))
    }
    BottomSheet(onDismiss, "Filters") {
        defaultFilters.forEach { filter ->
            ActionListItem(filter.name, description = filter.query, selected = filter == current, onClick = { choose(filter) })
        }
        Divider()
        SectionHeader("Custom filters")
        customFilters.forEach { filter ->
            ActionListItem(
                filter.name,
                description = filter.query,
                selected = filter == current,
                onClick = { choose(filter) },
                trailing = { IconButton(Octicons.Pencil16, "Edit ${filter.name}", { onDismiss(); onEdit(EditedFilter(filter, isNew = false)) }, iconSize = 16.dp) },
            )
        }
        val query = state.filter.query
        ActionListItem(
            if (current == null && !query.isEmpty) "Save the current filter" else "New filter",
            icon = Octicons.Plus16,
            description = "GitHub has no API for custom filters, so they stay on this device".takeIf { customFilters.isEmpty() },
            onClick = {
                onDismiss()
                onEdit(EditedFilter(CustomFilter("", if (current == null) query.toString() else ""), isNew = true))
            },
        )
    }
}

private data class EditedFilter(val filter: CustomFilter, val isNew: Boolean)

@Composable
private fun FilterDialog(edited: EditedFilter, model: InboxModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(edited.filter.name) }
    var query by remember { mutableStateOf(edited.filter.query) }
    PrimerDialog(
        title = if (edited.isNew) "New filter" else "Edit filter",
        onDismiss = onDismiss,
        buttons = {
            if (!edited.isNew) {
                Button("Delete", { onDismiss(); model.deleteFilter(edited.filter) }, variant = ButtonVariant.Danger)
            }
            Button("Cancel", onDismiss)
            Button(
                "Save",
                onClick = {
                    onDismiss()
                    model.saveFilter(CustomFilter(name.trim(), InboxQuery.parse(query).toString()), replaces = edited.filter.takeIf { !edited.isNew })
                    model.setQuery(InboxQuery.parse(query))
                },
                variant = ButtonVariant.Primary,
                enabled = name.isNotBlank() && !InboxQuery.parse(query).isEmpty,
            )
        },
    ) {
        FormField("Name") { TextInput(name, { name = it }, placeholder = "My team") }
        FormField("Filter", hint = QUERY_HINT) { TextInput(query, { query = it }, placeholder = "org:github reason:mention", maxLines = 3) }
    }
}

internal const val QUERY_HINT = "Use is:, reason:, repo: and org:, such as is:pr reason:review-requested repo:cli/cli. Other words search in titles."
