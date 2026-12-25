package io.github.kuucheen.bettergithub.feature.profile.teams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class TeamTab(val title: String) { Members("Members"), Repositories("Repositories"), Teams("Teams") }

private enum class TeamAction { AddMember, AddRepository, AddChild, Edit, Delete, Leave }

@Composable
fun TeamScreen(org: String, slug: String, model: TeamModel = koinViewModel { parametersOf(org, slug) }) {
    val navigator = LocalNavigator.current
    val state by model.details.state.collectAsStateWithLifecycle()
    val members by model.members.state.collectAsStateWithLifecycle()
    val details = state.valueOrNull
    var tab by rememberSaveable { mutableStateOf(TeamTab.Members) }
    var action by remember { mutableStateOf<TeamAction?>(null) }
    val isMember = members.items.any { it.person.isViewer }
    ShowMessages(model)
    Column {
        TopBar(details?.team?.name ?: slug, subtitle = org, onBack = navigator::back) {
            if (details != null) ActionMenu(teamMenu(org, slug, details.canAdminister, isMember) { action = it }) { open -> KebabButton(open) }
        }
        LoadContent(model.details) { TeamContent(org, it, tab, { tab = it }, model) { action = it } }
    }
    if (details != null) TeamActionDialog(org, details, action, model) { action = null }
}

@Composable
private fun teamMenu(org: String, slug: String, canAdminister: Boolean, isMember: Boolean, onSelect: (TeamAction) -> Unit): List<MenuItem> {
    val navigator = LocalNavigator.current
    val page = navigator.webUrl(Route.Team(org, slug)).orEmpty()
    val change = listOf(
        MenuItem("Edit team", Octicons.Pencil16) { onSelect(TeamAction.Edit) },
        MenuItem("New child team", Octicons.Plus16) { onSelect(TeamAction.AddChild) },
        MenuItem("Code review assignment on the web", Octicons.CodeReview16) { navigator.openInBrowser("$page/edit/review_assignment") },
        MenuItem("Delete team", Octicons.Trash16, danger = true) { onSelect(TeamAction.Delete) },
    )
    return listOfNotNull(
        MenuItem("Leave team", Octicons.SignOut16) { onSelect(TeamAction.Leave) }.takeIf { isMember },
        MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(page) },
    ) + if (canAdminister) change else emptyList()
}

@Composable
private fun TeamContent(org: String, details: TeamDetails, tab: TeamTab, onTab: (TeamTab) -> Unit, model: TeamModel, onAction: (TeamAction) -> Unit) {
    val navigator = LocalNavigator.current
    val canEdit = details.canAdminister
    val header: LazyListScope.() -> Unit = {
        item(key = "about") { AboutTeam(org, details) }
        item(key = "tabs") {
            val counts = listOf(details.team.memberCount, details.repoCount, details.team.childCount)
            UnderlineNav(
                TeamTab.entries.map { NavTab(it.title, count = counts[it.ordinal]) },
                tab.ordinal,
                { onTab(TeamTab.entries[it]) },
                background = PrimerTheme.colors.background.default,
            )
            Divider(color = PrimerTheme.colors.border.default)
        }
        if (canEdit) {
            item(key = "add") {
                val (text, action) = when (tab) {
                    TeamTab.Members -> "Add a member" to TeamAction.AddMember
                    TeamTab.Repositories -> "Add a repository" to TeamAction.AddRepository
                    TeamTab.Teams -> "New child team" to TeamAction.AddChild
                }
                ActionListItem(text, icon = Octicons.Plus16, onClick = { onAction(action) })
                Divider()
            }
        }
    }
    when (tab) {
        TeamTab.Members -> PagedList(
            model.members,
            key = { it.person.id },
            header = header,
            empty = { Blankslate("This team has no members", icon = Octicons.People24) },
        ) { MemberRow(it, canEdit, model) }
        TeamTab.Repositories -> PagedList(
            model.repositories,
            key = { it.repo.id },
            header = header,
            empty = { Blankslate("This team has no repositories", icon = Octicons.Repo24) },
        ) { TeamRepoRow(it, canEdit, model) }
        TeamTab.Teams -> PagedList(
            model.children,
            key = { it.id },
            header = header,
            empty = { Blankslate("This team has no child teams", icon = Octicons.People24) },
        ) { team -> TeamRow(team, { navigator.navigate(Route.Team(org, team.slug)) }) }
    }
}

@Composable
private fun AboutTeam(org: String, details: TeamDetails) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text(details.team.name, style = PrimerTheme.typography.titleLarge)
        Text(details.team.description.ifBlank { "This team has no description" }, color = muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(if (details.team.isSecret) "Secret" else "Visible", variant = LabelVariant.Muted)
            if (!details.notifies) Label("Notifications off", variant = LabelVariant.Muted)
        }
        details.parent?.let { parent -> LinkText("Part of ${parent.name}", { navigator.navigate(Route.Team(org, parent.slug)) }) }
        details.reviewAssignment?.let { IconText("Code review assignment: $it", Octicons.CodeReview16) }
    }
}

@Composable
private fun MemberRow(member: TeamMember, canEdit: Boolean, model: TeamModel) {
    val login = member.person.login
    var isRemoving by remember { mutableStateOf(false) }
    if (isRemoving) {
        ConfirmDialog(
            title = "Remove $login from this team?",
            text = "They lose the access to repositories they have through it, and their forks of private ones are deleted.",
            confirmText = "Remove member",
            onConfirm = { model.removeMember(login) },
            onDismiss = { isRemoving = false },
            danger = true,
        )
    }
    UserRow(
        member.person.summary,
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (member.isMaintainer) Label("Maintainer", variant = LabelVariant.Muted)
                if (canEdit) {
                    ActionMenu(
                        listOf(
                            if (member.isMaintainer) {
                                MenuItem("Change role to member", Octicons.Person16) { model.setMaintainer(member, false) }
                            } else {
                                MenuItem("Change role to maintainer", Octicons.ShieldLock16) { model.setMaintainer(member, true) }
                            },
                            MenuItem("Remove from team", Octicons.Trash16, danger = true) { isRemoving = true },
                        ),
                    ) { open -> KebabButton(open) }
                }
            }
        },
    )
}

@Composable
private fun TeamRepoRow(entry: TeamRepo, canEdit: Boolean, model: TeamModel) {
    val title = entry.role?.title ?: "Custom role"
    var isRemoving by remember { mutableStateOf(false) }
    if (isRemoving) {
        ConfirmDialog(
            title = "Remove ${entry.repo.summary.repo} from this team?",
            text = "Its members lose the access to the repository they have through the team.",
            confirmText = "Remove repository",
            onConfirm = { model.removeRepository(entry) },
            onDismiss = { isRemoving = false },
            danger = true,
        )
    }
    RepoRow(
        entry.repo.summary,
        showOwner = false,
        trailing = {
            if (canEdit) {
                val roles = RepoRole.entries.map { MenuItem(it.title, description = it.description, selected = it == entry.role) { model.setRole(entry, it) } }
                val remove = MenuItem("Remove from team", Octicons.Trash16, danger = true, startsGroup = true) { isRemoving = true }
                ActionMenu(roles + remove) { open -> Button(title, open, size = ButtonSize.Small, trailingIcon = Octicons.TriangleDown16) }
            } else {
                Label(title, variant = LabelVariant.Muted)
            }
        },
    )
}

@Composable
private fun TeamActionDialog(org: String, details: TeamDetails, action: TeamAction?, model: TeamModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val name = details.team.name
    val running by model.running.collectAsStateWithLifecycle()
    val isAdding = TeamModel.ADD in running
    val isSaving = SAVE_TEAM in running
    when (action) {
        null -> Unit
        TeamAction.AddMember -> AddDialog("Add a member to $name", "Username", "octocat", isAdding, onDismiss) { text, _ -> model.addMember(text, onDismiss) }
        TeamAction.AddRepository ->
            AddDialog("Add a repository to $name", "Repository", "$org/repository", isAdding, onDismiss, RepoRole.entries) { text, role ->
                model.addRepository(text, role ?: RepoRole.Read, onDismiss)
            }
        TeamAction.AddChild -> TeamDialog("New child team", "Create team", TeamInput(), canBeSecret = false, isSaving, onDismiss) { input ->
            model.createChild(input, onDismiss)
        }
        TeamAction.Edit -> TeamDialog(
            title = "Edit team",
            confirmText = "Update team",
            initial = details.input,
            canBeSecret = details.parent == null && details.team.childCount == 0,
            isSaving = isSaving,
            onDismiss = onDismiss,
        ) { input ->
            model.change(input) { slug ->
                onDismiss()
                if (slug != details.team.slug) navigator.replace(Route.Team(org, slug))
            }
        }
        TeamAction.Delete -> ConfirmDialog(
            title = "Delete $name?",
            text = "Its members lose the access to repositories they have through it. Child teams are deleted too.",
            confirmText = "Delete team",
            onConfirm = { model.delete(navigator::back) },
            onDismiss = onDismiss,
            danger = true,
            confirmationPhrase = details.team.slug,
        )
        TeamAction.Leave -> ConfirmDialog(
            title = "Leave $name?",
            text = "You lose the access to repositories you have through this team.",
            confirmText = "Leave team",
            onConfirm = { model.removeMember(details.viewerLogin) },
            onDismiss = onDismiss,
            danger = true,
        )
    }
}

/** Asks for one name and, if there are [roles], for one of them. */
@Composable
private fun AddDialog(
    title: String,
    label: String,
    placeholder: String,
    isAdding: Boolean,
    onDismiss: () -> Unit,
    roles: List<RepoRole> = emptyList(),
    onAdd: (text: String, role: RepoRole?) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(roles.firstOrNull()) }
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Add",
                { onAdd(text.trim(), role) },
                variant = ButtonVariant.Primary,
                enabled = text.isNotBlank(),
                loading = isAdding,
            )
        },
    ) {
        FormField(label, required = true) { TextInput(text, { text = it }, placeholder = placeholder) }
        roles.forEach { option ->
            ActionListItem(option.title, description = option.description, selected = option == role, onClick = { role = option })
        }
    }
}
