package io.github.kuucheen.bettergithub.feature.issues.labels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.issues.list.IssueFilter
import io.github.kuucheen.bettergithub.feature.issues.list.IssueQuery
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun LabelsScreen(repo: RepoId, model: LabelsModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    val state by model.labels.state.collectAsStateWithLifecycle()
    val openCounts by model.openCounts.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<RepoLabel?>(null) }
    ShowMessages(model)
    Column {
        TopBar("Labels", subtitle = "$repo", onBack = navigator::back) {
            if (header?.canTriage == true) IconButton(Octicons.Plus24, "New label", { creating = true })
        }
        LabelsFilter(model)
        Divider()
        PagedList(
            pager = model.labels,
            key = { it.id },
            header = { item(key = "count") { state.totalCount?.takeIf { it > 0 }?.let { LabelCount(it) } } },
            empty = { Blankslate("No labels", description = "There aren't any labels that match.", icon = Octicons.Tag24) },
        ) { label ->
            LabelItem(
                label = label,
                openCount = openCounts[label.id] ?: 0,
                onClick = { navigator.navigate(Route.Issues(repo, "${IssueQuery.Default.with(IssueFilter.Label, listOf(label.name))}")) },
                onEdit = { editing = label.id }.takeIf { header?.canTriage == true },
                onDelete = { deleting = label }.takeIf { header?.canTriage == true },
            )
        }
    }
    if (creating && header != null) {
        LabelEditor(
            null, model, onSave = { input -> model.create(header.id, input) { creating = false } }, onDismiss = { creating = false },
        )
    }
    state.items.firstOrNull { it.id == editing }?.let { label ->
        LabelEditor(label, model, onSave = { input -> model.edit(label, input) { editing = null } }, onDismiss = { editing = null })
    }
    deleting?.let { label ->
        ConfirmDialog(
            title = "Delete label",
            text = "Are you sure? Deleting \"${label.name}\" will remove it from all issues and pull requests.",
            confirmText = "Delete",
            danger = true,
            onConfirm = { model.delete(label) },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun LabelsFilter(model: LabelsModel) {
    val search by model.search.collectAsStateWithLifecycle()
    val sort by model.sort.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        SearchInput(search, model::search, Modifier.weight(1f), "Search all labels")
        ActionMenu(LabelSort.entries.map { option -> MenuItem(option.title, selected = option == sort) { model.sortBy(option) } }) { open ->
            FilterChip("Sort", active = sort != LabelSort.NameAscending, onClick = open)
        }
    }
}

@Composable
private fun LabelCount(count: Int) {
    Text(
        plural(count, "label"),
        Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
        style = PrimerTheme.typography.titleSmall,
    )
}

@Composable
private fun LabelItem(label: RepoLabel, openCount: Int, onClick: () -> Unit, onEdit: (() -> Unit)?, onDelete: (() -> Unit)?) {
    ActionListItem(
        onClick = onClick,
        trailing = if (onEdit == null || onDelete == null) {
            null
        } else {
            {
                val menu = listOf(
                    MenuItem("Edit", Octicons.Pencil16, onClick = onEdit),
                    MenuItem("Delete", Octicons.Trash16, danger = true, onClick = onDelete),
                )
                ActionMenu(menu) {
                    KebabButton(it, contentDescription = "Options for ${label.name}")
                }
            }
        },
    ) {
        IssueLabel(label.name, label.color)
        if (label.description.isNotBlank()) {
            Text(
                label.description,
                Modifier.padding(top = 6.dp),
                style = PrimerTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (openCount > 0) {
            Text(
                plural(openCount, "open issue"),
                Modifier.padding(top = 4.dp),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}
