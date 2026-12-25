package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.OrganizationProfile

private enum class ProfileDialog { Block, Leave }

@Composable
internal fun ProfileMenu(profile: Profile, model: ProfileModel) {
    var dialog by remember { mutableStateOf<ProfileDialog?>(null) }
    val items = when {
        profile.organization != null -> organizationItems(profile.organization, model) { dialog = ProfileDialog.Leave }
        profile.person?.isViewer == true -> emptyList()
        else -> personItems(profile, model) { dialog = ProfileDialog.Block }
    }
    ActionMenu(items + webItems(profile)) { open -> KebabButton(open) }
    when (dialog) {
        ProfileDialog.Block -> ConfirmDialog(
            title = "Block ${profile.login}?",
            text = "They can no longer follow you, contribute to your repositories, or comment on your work. You won't get notifications about them, " +
                "and both of you stop following each other.",
            confirmText = "Block",
            danger = true,
            onConfirm = { model.setBlocked(true) },
            onDismiss = { dialog = null },
        )
        ProfileDialog.Leave -> ConfirmDialog(
            title = "Leave ${profile.login}?",
            text = "You lose access to its private repositories and teams until an owner invites you again. Your forks of its private repositories are deleted.",
            confirmText = "Leave organization",
            danger = true,
            onConfirm = { model.leave() },
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

@Composable
private fun personItems(profile: Profile, model: ProfileModel, onBlock: () -> Unit): List<MenuItem> {
    val blocked by model.isBlocked.state.collectAsStateWithLifecycle()
    return listOf(
        if (blocked.valueOrNull == true) {
            MenuItem("Unblock ${profile.login}", Octicons.Unlock16) { model.setBlocked(false) }
        } else {
            MenuItem("Block ${profile.login}", Octicons.Blocked16, danger = true, onClick = onBlock)
        },
    )
}

@Composable
private fun organizationItems(organization: OrganizationProfile, model: ProfileModel, onLeave: () -> Unit): List<MenuItem> {
    if (!organization.viewerIsAMember) return emptyList()
    val state by model.membership.state.collectAsStateWithLifecycle()
    val membership = state.valueOrNull ?: return emptyList()
    return listOf(
        if (membership.isPublic) {
            MenuItem("Hide my membership", Octicons.EyeClosed16, "Everybody can see it now") { model.setMembershipPublic(false) }
        } else {
            MenuItem("Make my membership public", Octicons.Eye16, "Only members can see it now") { model.setMembershipPublic(true) }
        },
        MenuItem("Leave organization", Octicons.SignOut16, danger = true, onClick = onLeave),
    )
}

@Composable
private fun webItems(profile: Profile): List<MenuItem> {
    val navigator = LocalNavigator.current
    val page = navigator.webUrl(Route.User(profile.login)) ?: return emptyList()
    val isOwn = profile.person?.isViewer == true
    val site = page.removeSuffix(profile.login)
    return listOfNotNull(
        MenuItem("Open in browser", Octicons.LinkExternal16, startsGroup = true) { navigator.openInBrowser(page) },
        MenuItem("Report on the web", Octicons.Report16) { navigator.openInBrowser("${site}contact/report-abuse?report=${profile.login}") }.takeIf { !isOwn },
    )
}
