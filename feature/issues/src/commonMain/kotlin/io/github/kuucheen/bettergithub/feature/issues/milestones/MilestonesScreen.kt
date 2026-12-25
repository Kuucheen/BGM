package io.github.kuucheen.bettergithub.feature.issues.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.issues.OpenClosedTabs
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun MilestonesScreen(repo: RepoId, model: MilestonesModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val canEdit = rememberRepoHeader(repo)?.canTriage == true
    val filter by model.filter.collectAsStateWithLifecycle()
    val counts by model.counts.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val askToDelete = rememberMilestoneDeletion(model::delete)
    ShowMessages(model)
    Column {
        TopBar("Milestones", subtitle = "$repo", onBack = navigator::back) {
            if (canEdit) IconButton(Octicons.Plus24, "New milestone", { creating = true })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            OpenClosedTabs(
                !filter.closed, counts?.open, counts?.closed, { model.filter(filter.copy(closed = !it)) }, openIcon = Octicons.Milestone16,
            )
            val sorts = MilestoneSort.entries.map { sort ->
                MenuItem(sort.title, selected = sort == filter.sort) { model.filter(filter.copy(sort = sort)) }
            }
            ActionMenu(sorts) { open -> FilterChip("Sort", active = filter.sort != MilestoneSort.Updated, onClick = open) }
        }
        Divider()
        PagedList(
            pager = model.milestones,
            key = { it.number },
            empty = {
                Blankslate(
                    if (filter.closed) "No closed milestones" else "No open milestones",
                    description = "Milestones group issues and pull requests that belong to a goal or date.",
                    icon = Octicons.Milestone24,
                )
            },
        ) { milestone ->
            MilestoneRow(
                milestone = milestone,
                onClick = { navigator.navigate(Route.Milestone(repo, milestone.number)) },
                menu = if (canEdit) {
                    milestoneMenu(milestone, { editing = milestone.number }, { model.setClosed(milestone, it) }, { askToDelete(milestone) })
                } else {
                    emptyList()
                },
            )
        }
    }
    val running by model.running.collectAsStateWithLifecycle()
    val saving = MilestonesModel.SAVE in running
    if (creating) MilestoneEditor(null, saving, { input -> model.create(input) { creating = false } }, { creating = false })
    val state by model.milestones.state.collectAsStateWithLifecycle()
    state.items.firstOrNull { it.number == editing }?.let { milestone ->
        MilestoneEditor(milestone, saving, { input -> model.edit(milestone, input) { editing = null } }, { editing = null })
    }
}

@Composable
private fun MilestoneRow(milestone: Milestone, onClick: () -> Unit, menu: List<MenuItem>) {
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        trailing = if (menu.isEmpty()) {
            null
        } else {
            { ActionMenu(menu) { KebabButton(it, contentDescription = "Options for ${milestone.title}") } }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(milestone.title.trim(), style = PrimerTheme.typography.titleSmall)
            MilestoneDates(milestone)
            if (milestone.description.isNotBlank()) {
                Text(
                    milestone.description.trim(),
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MilestoneProgress(milestone, Modifier.padding(top = 2.dp))
        }
    }
}
