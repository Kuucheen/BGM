package io.github.kuucheen.bettergithub.feature.profile.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.repos.titleWithCount
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class PeopleTab(val title: String) { Members("Members"), Collaborators("Outside collaborators"), Invitations("Invitations") }

/** Something that needs a confirmation before it happens to [person]. */
private data class PendingChange(val person: PersonItem, val title: String, val text: String, val confirm: String, val change: () -> Unit)

@Composable
fun OrgPeopleScreen(org: String, model: OrgPeopleModel = koinViewModel { parametersOf(org) }) {
    val navigator = LocalNavigator.current
    val accessState by model.access.state.collectAsStateWithLifecycle()
    val progress by model.progress.collectAsStateWithLifecycle()
    val isOwner = accessState.valueOrNull?.isOwner == true
    var tab by rememberSaveable { mutableStateOf(PeopleTab.Members) }
    var isInviting by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<PendingChange?>(null) }
    ShowMessages(model)
    Column {
        TopBar(titleWithCount("People", progress.total), subtitle = org, onBack = navigator::back) {
            if (isOwner) IconButton(Octicons.PersonAdd16, "Invite member", { isInviting = true }, iconSize = 18.dp)
        }
        if (isOwner) {
            UnderlineNav(PeopleTab.entries.map { NavTab(it.title) }, tab.ordinal, { tab = PeopleTab.entries[it] })
            Divider(color = PrimerTheme.colors.border.default)
        }
        when (tab) {
            PeopleTab.Members -> Members(org, model, accessState.valueOrNull) { pending = it }
            PeopleTab.Collaborators -> Collaborators(org, model) { pending = it }
            PeopleTab.Invitations -> Invitations(model)
        }
    }
    if (isInviting) InviteDialog(org, model) { isInviting = false }
    pending?.let { ConfirmDialog(it.title, it.text, it.confirm, onConfirm = it.change, onDismiss = { pending = null }, danger = true) }
}

@Composable
private fun Members(org: String, model: OrgPeopleModel, access: OrgAccess?, onConfirm: (PendingChange) -> Unit) {
    val filter by model.filter.collectAsStateWithLifecycle()
    PagedList(
        pager = model.members,
        key = { it.person.id },
        header = {
            item(key = "filter") {
                SearchInput(
                    filter.query,
                    { text -> model.changeFilter { it.copy(query = text) } },
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (access?.isMember == true) 0.dp else 12.dp),
                    placeholder = "Find a member…",
                )
                if (access?.isMember == true) MemberFilterBar(filter, access.isOwner, model)
                Divider()
            }
        },
        empty = {
            if (filter.isActive) {
                Blankslate("No members match", icon = Octicons.People24) { Button("Clear filter", { model.changeFilter { MemberFilter() } }) }
            } else {
                Blankslate("$org has no public members", description = "Only members can see who else belongs to it.", icon = Octicons.People24)
            }
        },
    ) { member ->
        val person = member.person
        UserRow(
            person.summary,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (member.hasTwoFactor == false) Label("No 2FA", variant = LabelVariant.Attention)
                    if (member.isOwner == true) Label("Owner", variant = LabelVariant.Muted)
                    if (access?.isOwner == true && !person.isViewer) {
                        ActionMenu(memberActions(org, member, model, onConfirm)) { open -> KebabButton(open) }
                    } else if (person.canFollow) {
                        Button(if (person.isFollowing) "Unfollow" else "Follow", { model.toggleFollow(person) }, size = ButtonSize.Small)
                    }
                }
            },
        )
    }
}

@Composable
private fun MemberFilterBar(filter: MemberFilter, isOwner: Boolean, model: OrgPeopleModel) {
    FilterBar {
        ActionMenu(
            MemberRoleFilter.entries.map { role -> MenuItem(role.title, selected = role == filter.role) { model.changeFilter { it.copy(role = role) } } },
        ) { open -> FilterChip(if (filter.role == MemberRoleFilter.All) "Role" else filter.role.title, filter.role != MemberRoleFilter.All, open) }
        if (isOwner) {
            FilterChip("Without 2FA", filter.withoutTwoFactor, { model.changeFilter { it.copy(withoutTwoFactor = !it.withoutTwoFactor) } }, dropdown = false)
        }
    }
}

private fun memberActions(org: String, member: Member, model: OrgPeopleModel, onConfirm: (PendingChange) -> Unit): List<MenuItem> {
    val person = member.person
    val login = person.login
    return listOf(
        MenuItem(if (person.isFollowing) "Unfollow" else "Follow", Octicons.PersonAdd16) { model.toggleFollow(person) },
        if (member.isOwner == true) {
            MenuItem("Change role to member", Octicons.Person16, startsGroup = true) {
                onConfirm(PendingChange(person, "Make $login a member?", "They lose full access to $org.", "Change role") { model.setOwner(person, false) })
            }
        } else {
            MenuItem("Change role to owner", Octicons.ShieldLock16, startsGroup = true) {
                val text = "Owners have full access to $org, including its billing, members and all repositories."
                onConfirm(PendingChange(person, "Make $login an owner?", text, "Change role") { model.setOwner(person, true) })
            }
        },
        MenuItem("Convert to outside collaborator", Octicons.ArrowSwitch16) {
            val text = "They leave all teams and keep access only to repositories they work on now."
            onConfirm(PendingChange(person, "Convert $login to an outside collaborator?", text, "Convert") { model.convertToCollaborator(person) })
        },
        MenuItem("Remove from organization", Octicons.Trash16, danger = true) {
            val text = "They lose access to all repositories of $org, and their private forks are deleted."
            onConfirm(PendingChange(person, "Remove $login from $org?", text, "Remove member") { model.removeMember(person) })
        },
    )
}

@Composable
private fun Collaborators(org: String, model: OrgPeopleModel, onConfirm: (PendingChange) -> Unit) {
    PagedList(
        pager = model.collaborators,
        key = { it.id },
        empty = { Blankslate("No outside collaborators", description = "They work on some repositories without being members.", icon = Octicons.People24) },
    ) { person ->
        UserRow(
            person.summary,
            trailing = {
                val text = "They lose access to all repositories of $org."
                val remove = PendingChange(person, "Remove ${person.login} from all repositories?", text, "Remove") { model.removeCollaborator(person) }
                IconButton(Octicons.X16, "Remove ${person.login}", { onConfirm(remove) }, iconSize = 16.dp)
            },
        )
    }
}

@Composable
private fun Invitations(model: OrgPeopleModel) {
    PagedList(
        pager = model.invitations,
        key = { it.id },
        empty = { Blankslate("No pending invitations", icon = Octicons.Mail24) },
    ) { invitation ->
        val role = when (invitation.role) {
            "admin" -> "Owner"
            "billing_manager" -> "Billing manager"
            else -> "Member"
        }
        ActionListItem(
            invitation.invitee,
            description = listOfNotNull(
                role,
                invitation.inviter?.let { "invited by ${it.login}" },
                invitation.createdAt?.relativeTime(),
            ).joinToString(" · "),
            icon = Octicons.Mail16,
            trailing = { Button("Cancel", { model.cancelInvitation(invitation) }, size = ButtonSize.Small) },
        )
    }
}

@Composable
private fun InviteDialog(org: String, model: OrgPeopleModel, onDismiss: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    var invitee by remember { mutableStateOf("") }
    var asOwner by remember { mutableStateOf(false) }
    PrimerDialog(
        title = "Invite a member to $org",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Send invitation",
                { model.invite(invitee.trim(), asOwner, onDismiss) },
                variant = ButtonVariant.Primary,
                enabled = invitee.isNotBlank(),
                loading = OrgPeopleModel.INVITE in running,
            )
        },
    ) {
        FormField("Username or email address", required = true) { TextInput(invitee, { invitee = it }, placeholder = "octocat") }
        CheckboxRow("Owner", asOwner, { asOwner = it }, description = "Full access to the organization. Without this they become a member.")
    }
}
