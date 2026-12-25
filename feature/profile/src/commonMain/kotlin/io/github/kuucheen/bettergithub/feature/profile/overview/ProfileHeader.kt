package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.SocialAccountProvider
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.OrganizationProfile
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.PersonProfile
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.StatusFields

@Composable
internal fun PersonHeader(person: PersonProfile, model: ProfileModel) {
    val navigator = LocalNavigator.current
    val extras by model.publicProfile.state.collectAsStateWithLifecycle()
    var editsStatus by remember { mutableStateOf(false) }
    val editStatus = { editsStatus = true }.takeIf { person.isViewer }
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Identity(person.avatarUrl, person.name, listOfNotNull(person.login, person.pronouns?.ifBlank { null }).joinToString(" · "), isOrganization = false)
        person.status?.let { StatusBox(it.statusFields, onClick = editStatus) }
        if (person.bioHTML.isNotBlank()) GitHubHtml(person.bioHTML, compact = true)
        PersonButtons(person, model, onEditStatus = { editsStatus = true })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CountLink(person.followers.totalCount, if (person.followers.totalCount == 1) "follower" else "followers", Octicons.People16) {
                navigator.navigate(Route.Followers(person.login))
            }
            CountLink(person.following.totalCount, "following") { navigator.navigate(Route.Following(person.login)) }
        }
        Column {
            person.company?.ifBlank { null }?.let { company ->
                DetailLine(Octicons.Organization16, company, mentionedLogin(company)?.let { { navigator.navigate(Route.User(it)) } })
            }
            person.location?.ifBlank { null }?.let { DetailLine(Octicons.Location16, it) }
            extras.valueOrNull?.email?.ifBlank { null }?.let { DetailLine(Octicons.Mail16, it, { navigator.openInBrowser("mailto:$it") }) }
            person.websiteUrl?.ifBlank { null }?.let { DetailLine(Octicons.Link16, displayAddress(it), { navigator.openUrl(it) }) }
            person.socialAccounts.nodes.orEmpty().filterNotNull().forEach { account ->
                DetailLine(Octicons.Link16, account.displayName, { navigator.openUrl(account.url) }, hint = account.provider.title)
            }
            DetailLine(Octicons.Trophy16, "Achievements", { navigator.openInBrowser("${navigator.webUrl(Route.User(person.login))}?tab=achievements") }, "on the web")
        }
        Highlights(person)
        if (person.organizations.totalCount > 0) OrganizationAvatars(person)
    }
    if (editsStatus) StatusSheet(person.status?.statusFields, model, onDismiss = { editsStatus = false })
}

@Composable
internal fun OrganizationHeader(organization: OrganizationProfile, model: ProfileModel) {
    val navigator = LocalNavigator.current
    val extras by model.publicProfile.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        organization.archivedAt?.let {
            Banner("This organization was archived on ${it.formatDate(alwaysShowYear = true)} and is read-only.", variant = BannerVariant.Warning)
        }
        Identity(organization.avatarUrl, organization.name, organization.login, isOrganization = true)
        if (!organization.descriptionHTML.isNullOrBlank()) GitHubHtml(organization.descriptionHTML, compact = true)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FollowButton(organization.viewerIsFollowing, model::toggleFollow, Modifier.weight(1f))
            if (organization.hasSponsorsListing) SponsorButton(organization.login, organization.viewerIsSponsoring, Modifier.weight(1f))
        }
        Column {
            extras.valueOrNull?.followers?.takeIf { it > 0 }?.let { DetailLine(Octicons.People16, "${formatCount(it)} ${if (it == 1) "follower" else "followers"}") }
            organization.location?.ifBlank { null }?.let { DetailLine(Octicons.Location16, it) }
            organization.websiteUrl?.ifBlank { null }?.let { DetailLine(Octicons.Link16, displayAddress(it), { navigator.openUrl(it) }) }
            organization.twitterUsername?.ifBlank { null }?.let { DetailLine(Octicons.Link16, "@$it", { navigator.openInBrowser("https://x.com/$it") }, "X") }
            organization.email?.ifBlank { null }?.let { DetailLine(Octicons.Mail16, it, { navigator.openInBrowser("mailto:$it") }) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (organization.isVerified) Label("Verified", variant = LabelVariant.Success)
            if (organization.isSponsoringViewer) Label("Sponsors you", variant = LabelVariant.Sponsors)
            if (organization.viewerIsAMember) MembershipLabel(model)
        }
    }
}

@Composable
private fun MembershipLabel(model: ProfileModel) {
    val state by model.membership.state.collectAsStateWithLifecycle()
    val membership = state.valueOrNull
    Label(if (membership?.isOwner == true) "You're an owner" else "You're a member", variant = LabelVariant.Accent)
    if (membership != null) Label(if (membership.isPublic) "Public membership" else "Private membership", variant = LabelVariant.Muted)
}

@Composable
private fun Identity(avatarUrl: String, name: String?, details: String, isOrganization: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(avatarUrl, null, size = 80.dp, square = isOrganization)
        Column {
            if (!name.isNullOrBlank()) Text(name, style = PrimerTheme.typography.titleLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(details, style = PrimerTheme.typography.bodyLarge, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

@Composable
private fun StatusBox(status: StatusFields, onClick: (() -> Unit)?) {
    val colors = PrimerTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(PrimerShape)
            .border(1.dp, if (status.indicatesLimitedAvailability) colors.border.attentionMuted else colors.border.default, PrimerShape)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Edit status", onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(status.emojiText() ?: "💬")
        val message = status.message?.ifBlank { null } ?: if (status.indicatesLimitedAvailability) "Busy" else ""
        Text(message, Modifier.weight(1f), style = PrimerTheme.typography.bodySmall)
        if (status.indicatesLimitedAvailability) Label("Busy", variant = LabelVariant.Attention)
    }
}

@Composable
private fun PersonButtons(person: PersonProfile, model: ProfileModel, onEditStatus: () -> Unit) {
    val navigator = LocalNavigator.current
    if (!person.isViewer && !person.viewerCanFollow && !person.hasSponsorsListing) return
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (person.isViewer) {
            Button("Edit profile", { navigator.navigate(Route.EditProfile) }, Modifier.weight(1f))
            Button(if (person.status == null) "Set status" else "Edit status", onEditStatus, Modifier.weight(1f), leadingIcon = Octicons.Smiley16)
        } else {
            if (person.viewerCanFollow) FollowButton(person.viewerIsFollowing, model::toggleFollow, Modifier.weight(1f))
            if (person.hasSponsorsListing) SponsorButton(person.login, person.viewerIsSponsoring, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FollowButton(isFollowing: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) =
    Button(if (isFollowing) "Unfollow" else "Follow", onClick, modifier)

@Composable
private fun SponsorButton(login: String, isSponsoring: Boolean, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    Button(if (isSponsoring) "Sponsoring" else "Sponsor", { navigator.navigate(Route.Sponsors(login)) }, modifier, leadingIcon = Octicons.Heart16)
}

/** `1.2k followers`, with the number standing out. */
@Composable
private fun CountLink(count: Int, text: String, icon: ImageVector? = null, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        Modifier.clip(PrimerShape).clickable(onClick = onClick).heightIn(min = 32.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        if (icon != null) Octicon(icon, null, tint = muted)
        Text(formatCount(count), fontWeight = FontWeight.SemiBold)
        Text(text, color = muted)
    }
}

/** A fact about somebody. [hint] says where a link leads if the [text] doesn't. */
@Composable
private fun DetailLine(icon: ImageVector, text: String, onClick: (() -> Unit)? = null, hint: String? = null) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(PrimerShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 34.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Octicon(icon, null, tint = muted)
        Text(text, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (hint != null) Text(hint, style = PrimerTheme.typography.caption, color = muted, maxLines = 1)
    }
}

@Composable
private fun Highlights(person: PersonProfile) {
    val highlights = listOfNotNull(
        ("Staff" to LabelVariant.Accent).takeIf { person.isEmployee },
        ("GitHub Star" to LabelVariant.Attention).takeIf { person.isGitHubStar },
        ("Campus Expert" to LabelVariant.Done).takeIf { person.isCampusExpert },
        ("Security Bug Bounty Hunter" to LabelVariant.Muted).takeIf { person.isBountyHunter },
        ("Developer Program Member" to LabelVariant.Muted).takeIf { person.isDeveloperProgramMember },
        ("Available for hire" to LabelVariant.Success).takeIf { person.isHireable },
        ("Follows you" to LabelVariant.Muted).takeIf { person.isFollowingViewer },
        ("Sponsors you" to LabelVariant.Sponsors).takeIf { person.isSponsoringViewer },
    )
    if (highlights.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        highlights.forEach { (text, variant) -> Label(text, variant = variant) }
    }
}

@Composable
private fun OrganizationAvatars(person: PersonProfile) {
    val navigator = LocalNavigator.current
    val shown = person.organizations.nodes.orEmpty().filterNotNull()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        shown.forEach { Avatar(it.avatarUrl, it.login, size = 36.dp, square = true, onClick = { navigator.navigate(Route.User(it.login)) }) }
        val more = person.organizations.totalCount - shown.size
        if (more > 0) LinkText("+$more more", { navigator.navigate(Route.Organizations(person.login)) }, muted = true)
    }
}

private val SocialAccountProvider.title: String?
    get() = when (this) {
        SocialAccountProvider.TWITTER -> "X"
        SocialAccountProvider.LINKEDIN -> "LinkedIn"
        SocialAccountProvider.YOUTUBE -> "YouTube"
        SocialAccountProvider.NPM -> "npm"
        SocialAccountProvider.GENERIC, SocialAccountProvider.UNKNOWN__ -> null
        else -> name.lowercase().replaceFirstChar(Char::uppercase)
    }
