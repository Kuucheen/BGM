package io.github.kuucheen.bettergithub.feature.profile.teams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.feature.profile.people.OrgAccess
import io.github.kuucheen.bettergithub.feature.profile.repos.titleWithCount
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun TeamsScreen(org: String, model: TeamsModel = koinViewModel { parametersOf(org) }) {
    val navigator = LocalNavigator.current
    val accessState by model.access.state.collectAsStateWithLifecycle()
    val access = accessState.valueOrNull
    val query by model.query.collectAsStateWithLifecycle()
    val state by model.teams.state.collectAsStateWithLifecycle()
    val open by model.open.collectAsStateWithLifecycle()
    val children by model.children.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    var isCreating by remember { mutableStateOf(false) }
    ShowMessages(model)
    LoadMoreEffect(listState, model.teams)
    Column {
        TopBar(titleWithCount("Teams", state.totalCount?.takeIf { query.isBlank() && it > 0 }), subtitle = org, onBack = navigator::back) {
            if (access?.canCreateTeams == true) IconButton(Octicons.Plus24, "New team", { isCreating = true })
        }
        Refreshable(state.refreshing, model::refresh) {
            LazyColumn(Modifier.fillMaxSize(), listState) {
                item(key = "search") {
                    SearchInput(query, model::search, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), placeholder = "Find a team…")
                    Divider()
                }
                val tree = state.copy(items = emptyList())
                items(teamTree(state.items, open, children), key = { "${it.depth}:${it.team.id}" }) { node ->
                    TeamRow(node.team, { navigator.navigate(Route.Team(org, node.team.slug)) }, node, onToggle = { model.toggle(node.team) })
                    Divider()
                }
                if (state.items.isEmpty() || state.error != null || !state.endReached) {
                    pagedItems(tree, model.teams::retry, key = TeamItem::id, empty = { NoTeams(org, query, access) }) {}
                }
            }
        }
    }
    if (isCreating) {
        TeamDialog("New team", "Create team", TeamInput(), canBeSecret = true, SAVE_TEAM in running, onDismiss = { isCreating = false }) { input ->
            model.create(input) { isCreating = false }
        }
    }
}

@Composable
private fun NoTeams(org: String, query: String, access: OrgAccess?) = when {
    query.isNotBlank() -> Blankslate("No teams match", icon = Octicons.People24)
    access?.isMember == false -> Blankslate("Teams are private", description = "Only members of $org can see its teams.", icon = Octicons.Lock24)
    else -> Blankslate("No teams yet", description = "Teams group people for @mentions and access to repositories.", icon = Octicons.People24)
}

/** A team in a list. With a [node] it is part of a tree and can be opened. */
@Composable
internal fun TeamRow(team: TeamItem, onClick: () -> Unit, node: TeamNode? = null, onToggle: () -> Unit = {}) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        modifier = Modifier.padding(start = 24.dp * (node?.depth ?: 0)),
        onClick = onClick,
        leading = { Octicon(Octicons.People16, null, tint = muted) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (team.isSecret) Label("Secret", variant = LabelVariant.Muted)
                when {
                    node == null || team.childCount == 0 -> Unit
                    node.isLoading -> Spinner(size = 16.dp)
                    else -> IconButton(
                        if (node.isOpen) Octicons.ChevronDown16 else Octicons.ChevronRight16,
                        if (node.isOpen) "Hide child teams" else "Show child teams",
                        onToggle,
                        iconSize = 16.dp,
                    )
                }
            }
        },
    ) {
        Text(team.name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (team.description.isNotBlank()) {
            Text(team.description, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val children = if (team.childCount > 0) " · ${plural(team.childCount, "team")}" else ""
        Text(plural(team.memberCount, "member") + children, style = PrimerTheme.typography.caption, color = muted)
    }
}
