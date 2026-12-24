package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun InvitationsScreen(model: InvitationsModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    var declining by remember { mutableStateOf<RepositoryInvitation?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Invitations", onBack = navigator::back)
        LoadContent(model.invitations, Modifier.weight(1f)) { invitations ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                if (invitations.repositories.isEmpty() && invitations.organizations.isEmpty()) {
                    Blankslate(
                        "No invitations",
                        description = "Invitations to work on repositories or to join organizations appear here.",
                        icon = Octicons.PersonAdd24,
                    )
                }
                if (invitations.organizations.isNotEmpty()) SectionHeader("Organizations")
                invitations.organizations.forEach { OrganizationCard(it, model.webUrl, onJoin = { model.join(it) }) }
                if (invitations.repositories.isNotEmpty()) SectionHeader("Repositories")
                invitations.repositories.forEach { RepositoryCard(it, onAccept = { model.accept(it) }, onDecline = { declining = it }) }
            }
        }
    }
    declining?.let { invitation ->
        ConfirmDialog(
            title = "Decline invitation?",
            text = "To work on ${invitation.repository.fullName} later, you would have to be invited again.",
            confirmText = "Decline",
            onConfirm = { model.decline(invitation) },
            onDismiss = { declining = null },
            danger = true,
        )
    }
}

@Composable
private fun OrganizationCard(invitation: OrganizationInvitation, webUrl: String, onJoin: () -> Unit) {
    val navigator = LocalNavigator.current
    val organization = invitation.organization
    val role = when (invitation.role) {
        "admin" -> "as an owner"
        "billing_manager" -> "as a billing manager"
        else -> "as a member"
    }
    InvitationCard(organization.avatarUrl, organization.login, organization.description, "You are invited to join $role") {
        Button("Join", onJoin, variant = ButtonVariant.Primary)
        // Only organization owners can withdraw an invitation through the API.
        val page = "$webUrl/orgs/${organization.login}/invitation"
        Button("Decline on the website", { navigator.openInBrowser(page) }, trailingIcon = Octicons.LinkExternal16)
    }
}

@Composable
private fun RepositoryCard(invitation: RepositoryInvitation, onAccept: () -> Unit, onDecline: () -> Unit) {
    val repository = invitation.repository
    val details = listOfNotNull(
        invitation.inviter?.let { "Invited by ${it.login}" },
        "${invitation.permissions.replaceFirstChar(Char::uppercase)} access",
        invitation.createdAt?.relativeTime(),
    ).joinToString(" · ")
    InvitationCard(repository.owner.avatarUrl, repository.fullName, repository.description, details, square = false) {
        if (invitation.expired) {
            Label("Expired", variant = LabelVariant.Danger)
        } else {
            Button("Accept", onAccept, variant = ButtonVariant.Primary)
            Button("Decline", onDecline)
        }
    }
}

@Composable
private fun InvitationCard(
    avatarUrl: String,
    title: String,
    description: String?,
    details: String,
    square: Boolean = true,
    buttons: @Composable () -> Unit,
) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Avatar(avatarUrl, null, size = 40.dp, square = square)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(title, style = PrimerTheme.typography.titleSmall)
            if (!description.isNullOrBlank()) Text(description, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(details, style = PrimerTheme.typography.bodySmall, color = muted)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { buttons() }
        }
    }
    Divider()
}
