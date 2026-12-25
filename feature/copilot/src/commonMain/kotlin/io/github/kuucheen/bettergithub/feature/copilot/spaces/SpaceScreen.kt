package io.github.kuucheen.bettergithub.feature.copilot.spaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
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
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.shared.shareItems
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class Overlay { AddLink, AddNote, Invite, Delete }

@Composable
internal fun SpaceScreen(route: Route.CopilotSpace, model: SpaceModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val state by model.details.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    val space = state.valueOrNull?.space
    ShowMessages(model)
    if (editing && space != null) {
        SpaceForm(
            title = "Edit Space",
            initial = space.toDraft(),
            isOrg = route.isOrg,
            saving = SpaceModel.SAVE in running,
            onSave = { draft -> model.save(draft) { editing = false } },
            onClose = { editing = false },
        )
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(space?.name ?: "Copilot Space", subtitle = route.login, onBack = navigator::back) {
            if (space != null) {
                val menu = listOf(
                    MenuItem("Edit", Octicons.Pencil16) { editing = true },
                    MenuItem("Delete", Octicons.Trash16, danger = true) { overlay = Overlay.Delete },
                ) + space.htmlUrl?.let(navigator::shareItems).orEmpty()
                ActionMenu(menu) { open -> KebabButton(open) }
            }
        }
        LoadContent(model.details) { SpaceContent(it, route, model) { chosen -> overlay = chosen } }
    }
    val close = { overlay = null }
    when (overlay) {
        Overlay.AddLink -> AddLinkDialog(model, close)
        Overlay.AddNote -> AddNoteDialog(model, close)
        Overlay.Invite -> InviteDialog(model, close)
        Overlay.Delete -> ConfirmDialog(
            title = "Delete this Space?",
            text = "Its instructions and sources are gone for everyone who uses it. The repositories and issues themselves stay.",
            confirmText = "Delete Space",
            onConfirm = { model.delete(navigator::back) },
            onDismiss = close,
            danger = true,
        )
        null -> Unit
    }
}

/** Something the user is asked about before it is taken out of the Space. */
private class Removal(val name: String, val text: String, val remove: () -> Unit)

@Composable
private fun SpaceContent(details: SpaceDetails, route: Route.CopilotSpace, model: SpaceModel, onOverlay: (Overlay) -> Unit) {
    var reading by remember { mutableStateOf<Resource?>(null) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "header") { SpaceHeader(details.space, route.isOrg) }
        item(key = "sources") {
            SectionHeader("Sources", Modifier.padding(top = 8.dp), count = details.resources.size) {
                val items = listOf(
                    MenuItem("Link", Octicons.Link16, "Repository, file, issue or pull request") { onOverlay(Overlay.AddLink) },
                    MenuItem("Note", Octicons.Note16, "Text you write yourself") { onOverlay(Overlay.AddNote) },
                )
                ActionMenu(items) { open -> Button("Add", open, size = ButtonSize.Small, leadingIcon = Octicons.Plus16) }
            }
        }
        if (details.resources.isEmpty()) item(key = "no-sources") { Hint("Copilot only knows the instructions so far.") }
        items(details.resources, key = { "resource:${it.id}" }) { resource ->
            ResourceRow(resource, onRead = { reading = resource }, onRemove = {
                val text = if (resource.text != null) "Its text is deleted with it." else "Copilot no longer knows it in this Space."
                removing = Removal(resource.title, text) { model.remove(resource) }
            })
        }
        details.collaborators?.let { collaborators ->
            collaborators(collaborators, model, onInvite = { onOverlay(Overlay.Invite) }) { person ->
                removing = Removal(person.name.takeIf { person.isTeam } ?: person.identifier, "They lose the access they were given to this Space.") {
                    model.setRole(person, SpaceRole.None)
                }
            }
        }
    }
    reading?.let { note ->
        BottomSheet({ reading = null }, note.title) { SelectionContainer { Text(note.text.orEmpty(), Modifier.padding(16.dp)) } }
    }
    removing?.let { removal ->
        ConfirmDialog(
            title = "Remove ${removal.name}?",
            text = removal.text,
            confirmText = "Remove",
            onConfirm = removal.remove,
            onDismiss = { removing = null },
            danger = true,
        )
    }
}

@Composable
private fun SpaceHeader(space: Space, isOrg: Boolean) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        space.description?.ifBlank { null }?.let { Text(it) }
        val visibility = when {
            !space.isShared -> "Only collaborators can see this Space"
            isOrg -> "Everyone in the organization can use this Space"
            else -> "Everyone can see this Space"
        }
        Text("$visibility · Updated ${space.updatedAt.relativeTime()}", style = PrimerTheme.typography.caption, color = muted)
        space.htmlUrl?.let { url ->
            Button(
                "Chat on github.com",
                { navigator.openInBrowser(url) },
                Modifier.fillMaxWidth(),
                variant = ButtonVariant.Primary,
                leadingIcon = Octicons.Copilot16,
                trailingIcon = Octicons.LinkExternal16,
            )
        }
        space.generalInstructions?.ifBlank { null }?.let { instructions ->
            BorderBox(header = { Text("Instructions", style = PrimerTheme.typography.titleSmall) }) {
                SelectionContainer { Text(instructions, Modifier.padding(16.dp)) }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = PrimerTheme.colors.foreground.muted)

@Composable
private fun ResourceRow(resource: Resource, onRead: () -> Unit, onRemove: () -> Unit) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    val open = resource.route?.let { route -> { navigator.navigate(route) } } ?: onRead.takeIf { resource.text != null }
    ActionListItem(
        onClick = open,
        leading = { if (resource.state != null) StateIcon(resource.state) else Octicon(resource.icon, null, tint = muted) },
        trailing = { ActionMenu(listOf(MenuItem("Remove from Space", Octicons.Trash16, danger = true, onClick = onRemove))) { show -> KebabButton(show) } },
    ) {
        Text(resource.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        resource.subtitle?.let {
            Text(it, style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
    }
}

private fun LazyListScope.collaborators(
    collaborators: List<Collaborator>,
    model: SpaceModel,
    onInvite: () -> Unit,
    onRemove: (Collaborator) -> Unit,
) {
    item(key = "collaborators") {
        SectionHeader("Collaborators", Modifier.padding(top = 16.dp), count = collaborators.size) {
            Button("Invite", onInvite, size = ButtonSize.Small, leadingIcon = Octicons.PersonAdd16)
        }
        if (collaborators.isEmpty()) Hint("Nobody else works on this Space.")
    }
    items(collaborators, key = { "collaborator:${it.isTeam}:${it.id}" }) { CollaboratorRow(it, model, onRemove = { onRemove(it) }) }
}

@Composable
private fun CollaboratorRow(collaborator: Collaborator, model: SpaceModel, onRemove: () -> Unit) {
    val navigator = LocalNavigator.current
    val roles = listOf(SpaceRole.Reader, SpaceRole.Writer, SpaceRole.Admin)
    val menu = roles.map { role -> MenuItem(role.title, selected = role == collaborator.role) { model.setRole(collaborator, role) } } +
        MenuItem("Remove", Octicons.X16, danger = true, startsGroup = true, onClick = onRemove)
    ActionListItem(
        onClick = collaborator.login?.let { login -> { navigator.navigate(Route.User(login)) } },
        verticalAlignment = Alignment.CenterVertically,
        leading = {
            if (collaborator.isTeam) Octicon(Octicons.People16, "Team", tint = PrimerTheme.colors.foreground.muted) else Avatar(collaborator.avatarUrl, null)
        },
        trailing = { ActionMenu(menu) { open -> Button(collaborator.role.title, open, size = ButtonSize.Small, trailingIcon = Octicons.TriangleDown16) } },
    ) {
        val teamName = collaborator.name.takeIf { collaborator.isTeam }
        Text(teamName ?: collaborator.identifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (collaborator.isTeam) Label("Team")
    }
}
