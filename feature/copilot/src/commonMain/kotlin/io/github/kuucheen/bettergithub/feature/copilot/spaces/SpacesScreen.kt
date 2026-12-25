package io.github.kuucheen.bettergithub.feature.copilot.spaces

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun SpacesScreen(route: Route.CopilotSpaces, model: SpacesModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    if (creating) {
        SpaceForm(
            title = "New Space",
            initial = SpaceDraft(),
            isOrg = route.isOrg,
            saving = SpacesModel.CREATE in running,
            onSave = { draft ->
                model.create(draft) {
                    creating = false
                    navigator.navigate(it)
                }
            },
            onClose = { creating = false },
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Copilot Spaces", subtitle = route.login, onBack = navigator::back) {
            // Nobody can make Spaces for another user.
            if (route.isOrg || route.login == model.viewer) IconButton(Octicons.Plus24, "New Space", { creating = true })
        }
        PagedList(
            pager = model.spaces,
            key = Space::number,
            header = { item(key = "owner") { OwnerFilter(route, model) } },
            empty = {
                Blankslate(
                    "No Spaces yet",
                    description = "A Space gives Copilot Chat instructions and sources, such as repositories, files and notes, to answer from.",
                    icon = Octicons.Copilot24,
                )
            },
        ) { space -> SpaceRow(space, route.isOrg) { navigator.navigate(Route.CopilotSpace(route.login, space.number, route.isOrg)) } }
    }
}

@Composable
private fun OwnerFilter(route: Route.CopilotSpaces, model: SpacesModel) {
    val navigator = LocalNavigator.current
    val organizations by model.organizations.state.collectAsStateWithLifecycle()
    val owners = listOfNotNull(model.viewer?.let { Route.CopilotSpaces(it) }) +
        organizations.valueOrNull.orEmpty().map { Route.CopilotSpaces(it, isOrg = true) }
    if (owners.size < 2) return
    val items = owners.map { MenuItem(it.login, selected = it == route) { if (it != route) navigator.replace(it) } }
    FilterBar { ActionMenu(items) { open -> FilterChip("Owner: ${route.login}", active = true, open) } }
}

@Composable
private fun SpaceRow(space: Space, isOrg: Boolean, onClick: () -> Unit) {
    val typography = PrimerTheme.typography
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = { Octicon(Octicons.Copilot16, null, Modifier.padding(top = 2.dp), tint = muted) },
        trailing = { if (space.isShared) Label(if (isOrg) "Organization" else "Public") },
    ) {
        Text(space.name, style = typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        space.description?.ifBlank { null }?.let {
            Text(it, style = typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text("Updated ${space.updatedAt.relativeTime()}", Modifier.padding(top = 4.dp), style = typography.caption, color = muted)
    }
}
