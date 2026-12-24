package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.FundingPlatform
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.feature.repo.create.TemplateChoice
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import org.koin.compose.koinInject

private enum class RepoSheet { Lists, Watch, Sponsor }

/** The buttons below the description: star, watch, fork and sponsor. */
@Composable
internal fun RepoActions(repository: RepoOverviewQuery.Repository, model: RepoModel) {
    val navigator = LocalNavigator.current
    val templates = koinInject<TemplateChoice>()
    var sheet by remember { mutableStateOf<RepoSheet?>(null) }
    val repo = repository.id()
    if (repository.isTemplate) {
        Button(
            "Use this template",
            {
                templates.offer(repo)
                navigator.navigate(Route.NewRepo)
            },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            variant = ButtonVariant.Primary,
        )
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        StarButton(repository.viewerHasStarred, model::toggleStar, { sheet = RepoSheet.Lists }, Modifier.weight(1.25f))
        if (repository.viewerCanSubscribe) {
            val (text, icon) = when (repository.viewerSubscription) {
                SubscriptionState.SUBSCRIBED -> "Unwatch" to Octicons.Eye16
                SubscriptionState.IGNORED -> "Ignoring" to Octicons.BellSlash16
                else -> "Watch" to Octicons.Eye16
            }
            Button(text, { sheet = RepoSheet.Watch }, Modifier.weight(1f), leadingIcon = icon)
        }
        Button(
            "Fork",
            { navigator.navigate(Route.Fork(repo)) },
            Modifier.weight(0.85f),
            leadingIcon = Octicons.RepoForked16,
            enabled = repository.forkingAllowed,
        )
        if (repository.fundingLinks.isNotEmpty()) {
            IconButton(
                Octicons.Heart16, "Sponsor", { sheet = RepoSheet.Sponsor },
                tint = PrimerTheme.colors.foreground.sponsors, bordered = true, iconSize = 16.dp,
            )
        }
    }
    when (sheet) {
        RepoSheet.Lists -> StarListsSheet(repository.id, repository.viewerHasStarred, model) { sheet = null }
        RepoSheet.Watch -> WatchSheet(repository, model::watch) { sheet = null }
        RepoSheet.Sponsor -> SponsorSheet(repository) { sheet = null }
        null -> Unit
    }
}

/** Star on the left, and the lists it can be filed in behind the arrow, as on github.com. */
@Composable
private fun StarButton(starred: Boolean, onToggle: () -> Unit, onOpenLists: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Row(
        modifier.height(38.dp).clip(PrimerShape).background(colors.button.defaultBg).border(1.dp, colors.button.defaultBorder, PrimerShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onToggle),
            Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            Octicon(
                if (starred) Octicons.StarFill16 else Octicons.Star16, null,
                tint = if (starred) colors.button.star else colors.foreground.muted,
            )
            Text(if (starred) "Starred" else "Star", style = PrimerTheme.typography.button, color = colors.button.defaultFg, maxLines = 1)
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(colors.button.defaultBorder))
        Box(
            Modifier.width(36.dp).fillMaxHeight().clickable(
                role = Role.Button, onClick = onOpenLists,
            ).semantics { contentDescription = "Add to list" },
            Alignment.Center,
        ) { Octicon(Octicons.TriangleDown16, null, tint = colors.foreground.muted) }
    }
}

@Composable
private fun WatchSheet(repository: RepoOverviewQuery.Repository, onSelect: (SubscriptionState) -> Unit, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val current = repository.viewerSubscription ?: SubscriptionState.UNSUBSCRIBED
    val choose = { state: SubscriptionState ->
        onSelect(state)
        onDismiss()
    }
    BottomSheet(onDismiss, title = "Notifications") {
        WatchOption(
            "Participating and @mentions",
            "Only receive notifications from this repository when participating or @mentioned.",
            current == SubscriptionState.UNSUBSCRIBED,
        ) {
            choose(SubscriptionState.UNSUBSCRIBED)
        }
        WatchOption("All Activity", "Notified of all notifications on this repository.", current == SubscriptionState.SUBSCRIBED) {
            choose(SubscriptionState.SUBSCRIBED)
        }
        WatchOption("Ignore", "Never be notified.", current == SubscriptionState.IGNORED) { choose(SubscriptionState.IGNORED) }
        ActionListItem(
            text = "Custom",
            description = "Select events you want to be notified of in addition to participating and @mentions. Opens in the browser.",
            icon = Octicons.LinkExternal16,
            onClick = {
                onDismiss()
                navigator.openInBrowser(repository.url)
            },
        )
    }
}

@Composable
private fun WatchOption(title: String, description: String, selected: Boolean, onClick: () -> Unit) {
    ActionListItem(onClick = onClick, selected = selected, leading = { RadioButton(selected, null) }) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        Text(description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
    }
}

@Composable
private fun SponsorSheet(repository: RepoOverviewQuery.Repository, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    BottomSheet(onDismiss, title = "Sponsor ${repository.name}") {
        repository.fundingLinks.forEach { link ->
            ActionListItem(
                leading = {
                    val login = link.url.trimEnd('/').substringAfterLast('/')
                    if (link.platform == FundingPlatform.GITHUB) Avatar(
                        "${link.url.substringBeforeLast('/')}/$login.png", null, size = 24.dp,
                    )
                    else Octicon(Octicons.Heart16, null, tint = PrimerTheme.colors.foreground.sponsors, size = 24.dp)
                },
                onClick = {
                    onDismiss()
                    navigator.openUrl(link.url)
                },
            ) {
                Text(link.platform.title(), style = PrimerTheme.typography.titleSmall)
                Text(link.url.substringAfter("://"), style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}

private fun FundingPlatform.title(): String = when (this) {
    FundingPlatform.GITHUB -> "GitHub Sponsors"
    FundingPlatform.PATREON -> "Patreon"
    FundingPlatform.OPEN_COLLECTIVE -> "Open Collective"
    FundingPlatform.KO_FI -> "Ko-fi"
    FundingPlatform.TIDELIFT -> "Tidelift"
    FundingPlatform.COMMUNITY_BRIDGE -> "CommunityBridge"
    FundingPlatform.LIBERAPAY -> "Liberapay"
    FundingPlatform.ISSUEHUNT -> "IssueHunt"
    FundingPlatform.LFX_CROWDFUNDING -> "LFX Crowdfunding"
    FundingPlatform.POLAR -> "Polar"
    FundingPlatform.BUY_ME_A_COFFEE -> "Buy Me a Coffee"
    FundingPlatform.THANKS_DEV -> "thanks.dev"
    else -> "Website"
}
