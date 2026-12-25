package io.github.kuucheen.bettergithub.feature.reposettings.access

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorPicker
import io.github.kuucheen.bettergithub.feature.reposettings.ActorScope
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Changes to somebody's access that need another decision before they are sent. */
private sealed interface AccessDialog {
    data object Search : AccessDialog

    data class ChooseRole(val title: String, val current: Role?, val onPick: (Role) -> Unit) : AccessDialog

    data class Confirm(val title: String, val text: String, val button: String, val danger: Boolean, val onConfirm: () -> Unit) : AccessDialog
}

@Composable
fun AccessScreen(repo: RepoId, model: AccessModel = koinViewModel { parametersOf(repo) }) {
    val repositoryState by model.repository.state.collectAsStateWithLifecycle()
    val teams by model.teams.state.collectAsStateWithLifecycle()
    val invitations by model.invitations.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<AccessDialog?>(null) }
    val repository = repositoryState.valueOrNull
    val hasRoles = repository?.isInOrganization == true
    SettingsPage(
        if (repository?.isInOrganization == false) "Collaborators" else "Collaborators and teams",
        repo, "access", model,
        // What can be granted depends on who owns the repository.
        actions = { IconButton(Octicons.PersonAdd16, "Add people or teams", { dialog = AccessDialog.Search }, enabled = repository != null) },
    ) {
        PagedList(
            pager = model.collaborators,
            key = { "person:${it.login}" },
            header = {
                if (repository != null) item(key = "visibility") { VisibilityNotice(repository.visibility) }
                teamItems(teams.valueOrNull.orEmpty(), model) { dialog = it }
                invitationItems(invitations.valueOrNull.orEmpty(), hasRoles, model) { dialog = it }
                item(key = "people") {
                    SectionHeader("People") { if (hasRoles) AffiliationFilter(model) }
                    Divider()
                }
            },
            empty = {
                Blankslate("You haven't invited any collaborators yet", icon = Octicons.People24) {
                    Button("Add people", { dialog = AccessDialog.Search }, variant = ButtonVariant.Primary, enabled = repository != null)
                }
            },
        ) { CollaboratorRow(it, isOwner = it.login == repo.owner, hasRoles, model) { dialog = it } }
    }
    AccessDialogs(repo, dialog, hasRoles, model) { dialog = it }
}

@Composable
private fun AccessDialogs(repo: RepoId, dialog: AccessDialog?, hasRoles: Boolean, model: AccessModel, show: (AccessDialog?) -> Unit) {
    fun invite(actor: Actor) = show(
        if (hasRoles) {
            AccessDialog.ChooseRole("Choose a role for ${actor.name}", null) { model.add(actor, it) }
        } else {
            AccessDialog.Confirm(
                "Add ${actor.handle} to $repo", "They will get an invitation. Collaborators can push to this repository.", "Add",
                danger = false,
            ) { model.add(actor, null) }
        },
    )
    when (dialog) {
        null -> Unit
        AccessDialog.Search -> ActorPicker(
            repo, if (hasRoles) "Add people or teams" else "Add people", ActorScope.Anyone, emptyList(), ::invite,
            // Picking somebody opens the next question before the panel closes.
            onDismiss = { if (dialog == AccessDialog.Search) show(null) },
        )
        is AccessDialog.ChooseRole -> RoleSheet(dialog, onDismiss = { show(null) })
        is AccessDialog.Confirm -> ConfirmDialog(dialog.title, dialog.text, dialog.button, dialog.onConfirm, { show(null) }, dialog.danger)
    }
}

@Composable
private fun RoleSheet(question: AccessDialog.ChooseRole, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, question.title) {
        Role.entries.forEach { role ->
            ActionListItem(
                text = role.name,
                description = role.description,
                selected = role == question.current,
                onClick = {
                    onDismiss()
                    question.onPick(role)
                },
                trailing = if (role == question.current) ({ Octicon(Octicons.Check16, "Current role") }) else null,
            )
        }
    }
}

@Composable
private fun VisibilityNotice(visibility: String) {
    val (icon, title, text) = when (visibility) {
        "public" -> Triple(Octicons.Globe16, "Public repository", "This repository is public and visible to anyone.")
        "internal" -> Triple(Octicons.Organization16, "Internal repository", "Everyone in the enterprise can see this repository.")
        else -> Triple(Octicons.Lock16, "Private repository", "Only those with access to this repository can view it.")
    }
    NoticeRow(icon, title, text)
    Divider()
}

@Composable
private fun NoticeRow(icon: ImageVector, title: String, text: String) {
    ActionListItem(title, description = text, icon = icon)
}

@Composable
private fun AffiliationFilter(model: AccessModel) {
    var affiliation by remember { mutableStateOf(model.affiliation) }
    ActionMenu(
        Affiliation.entries.map { option ->
            MenuItem(option.title, selected = option == affiliation) {
                affiliation = option
                model.show(option)
            }
        },
    ) { open -> FilterChip(affiliation.title, active = false, open) }
}

private fun LazyListScope.teamItems(teams: List<TeamAccess>, model: AccessModel, ask: (AccessDialog) -> Unit) {
    if (teams.isEmpty()) return
    item(key = "teams") {
        SectionHeader("Teams", count = teams.size)
        Divider()
    }
    items(teams.size, key = { "team:${teams[it].id}" }) { index ->
        val team = teams[index]
        AccessRow(
            title = team.name,
            subtitle = team.description?.ifBlank { null } ?: team.slug,
            leading = { Octicon(Octicons.People24, null, tint = PrimerTheme.colors.foreground.muted, size = 24.dp) },
            role = team.permission,
            menu = listOf(
                changeRole(team.name, team.permission, ask) { model.setRole(team, it) },
                removeAccess(team.name, ask) { model.remove(team) },
            ),
        )
        Divider()
    }
}

private fun LazyListScope.invitationItems(invitations: List<Invitation>, hasRoles: Boolean, model: AccessModel, ask: (AccessDialog) -> Unit) {
    if (invitations.isEmpty()) return
    item(key = "invitations") {
        SectionHeader("Pending invitations", count = invitations.size)
        Divider()
    }
    items(invitations.size, key = { "invitation:${invitations[it].id}" }) { index ->
        val invitation = invitations[index]
        val name = invitation.invitee?.login ?: "Invited by email"
        AccessRow(
            title = name,
            subtitle = if (invitation.expired) "Expired" else "Invited ${invitation.createdAt.relativeTime()}",
            leading = { Avatar(invitation.invitee?.avatarUrl, null, size = 32.dp) },
            role = invitation.permissions,
            menu = listOfNotNull(
                if (hasRoles) changeRole(name, invitation.permissions, ask) { model.setRole(invitation, it) } else null,
                MenuItem("Cancel invitation", Octicons.X16, danger = true) {
                    ask(
                        AccessDialog.Confirm("Cancel invitation", "$name can no longer accept the invitation.", "Cancel invitation", danger = true) {
                            model.cancel(invitation)
                        },
                    )
                },
            ),
        )
        Divider()
    }
}

@Composable
private fun CollaboratorRow(collaborator: Collaborator, isOwner: Boolean, hasRoles: Boolean, model: AccessModel, ask: (AccessDialog) -> Unit) {
    val navigator = LocalNavigator.current
    AccessRow(
        title = collaborator.login,
        subtitle = null,
        leading = { Avatar(collaborator.avatarUrl, null, size = 32.dp) },
        role = if (isOwner) "owner" else collaborator.roleName,
        onClick = { navigator.navigate(Route.User(collaborator.login)) },
        menu = if (isOwner) {
            emptyList()
        } else {
            listOfNotNull(
                if (hasRoles) changeRole(collaborator.login, collaborator.roleName, ask) { model.setRole(collaborator, it) } else null,
                removeAccess(collaborator.login, ask) { model.remove(collaborator) },
            )
        },
    )
}

private fun changeRole(name: String, current: String, ask: (AccessDialog) -> Unit, onPick: (Role) -> Unit) =
    MenuItem("Change role", Octicons.Pencil16) { ask(AccessDialog.ChooseRole("Choose a role for $name", Role.of(current), onPick)) }

private fun removeAccess(name: String, ask: (AccessDialog) -> Unit, onRemove: () -> Unit) =
    MenuItem("Remove access", Octicons.Trash16, danger = true) {
        ask(
            AccessDialog.Confirm(
                "Remove $name", "$name will lose access to this repository, unless it is also granted in another way. " +
                    "Private forks of it will be deleted.",
                "Remove access", danger = true, onRemove,
            ),
        )
    }

/** Somebody with their role and what can be changed about it. */
@Composable
private fun AccessRow(
    title: String,
    subtitle: String?,
    leading: @Composable () -> Unit,
    role: String,
    menu: List<MenuItem>,
    onClick: (() -> Unit)? = null,
) {
    ActionListItem(
        onClick = onClick,
        leading = leading,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(Role.title(role), variant = LabelVariant.Muted)
                if (menu.isNotEmpty()) ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Manage $title") }
            }
        },
    ) {
        Column(Modifier.padding(vertical = 2.dp)) {
            Text(title, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) MutedText(subtitle)
        }
    }
}
