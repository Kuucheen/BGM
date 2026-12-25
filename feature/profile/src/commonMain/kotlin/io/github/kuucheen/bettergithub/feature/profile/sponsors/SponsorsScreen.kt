package io.github.kuucheen.bettergithub.feature.profile.sponsors

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.profile.PersonRow
import io.github.kuucheen.bettergithub.feature.profile.graphql.SponsorsOverviewQuery
import io.github.kuucheen.bettergithub.feature.profile.overview.fullName
import io.github.kuucheen.bettergithub.feature.profile.toItem
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class SponsorsTab(val title: String) { About("About"), Sponsors("Sponsors"), Sponsoring("Sponsoring") }

@Composable
fun SponsorsScreen(login: String, model: SponsorsModel = koinViewModel { parametersOf(login) }) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column {
        TopBar("GitHub Sponsors", subtitle = login, onBack = navigator::back) {
            IconButton(Octicons.ShareAndroid16, "Share", { navigator.webUrl(Route.Sponsors(login))?.let(navigator::share) }, iconSize = 18.dp)
        }
        LoadContent(model.overview) { owner -> SponsorsContent(login, owner, model) }
    }
}

@Composable
private fun SponsorsContent(login: String, owner: SponsorsOverviewQuery.RepositoryOwner, model: SponsorsModel) {
    val sponsorable = owner.onSponsorable ?: return
    val listing = sponsorable.sponsorsListing
    val tabs = SponsorsTab.entries.filter { it != SponsorsTab.About || listing != null }
    var tab by rememberSaveable { mutableStateOf(if (listing == null) SponsorsTab.Sponsoring else SponsorsTab.About) }
    Column {
        UnderlineNav(
            tabs.map {
                NavTab(
                    it.title,
                    count = when (it) {
                        SponsorsTab.About -> null
                        SponsorsTab.Sponsors -> sponsorable.sponsors.totalCount
                        SponsorsTab.Sponsoring -> sponsorable.sponsoring.totalCount
                    },
                )
            },
            tabs.indexOf(tab),
            { tab = tabs[it] },
        )
        Divider(color = PrimerTheme.colors.border.default)
        when (tab) {
            SponsorsTab.About -> if (listing != null) SponsorsListing(login, owner, listing)
            SponsorsTab.Sponsors -> PagedList(
                model.sponsors,
                key = { it.id },
                empty = { Blankslate("$login doesn't have public sponsors", icon = Octicons.Heart24) },
            ) { PersonRow(it, model::toggleFollow) }
            SponsorsTab.Sponsoring -> PagedList(
                model.sponsoring,
                key = { it.id },
                empty = { Blankslate("$login isn't sponsoring anyone publicly", icon = Octicons.Heart24) },
            ) { PersonRow(it, model::toggleFollow) }
        }
    }
}

@Composable
private fun SponsorsListing(login: String, owner: SponsorsOverviewQuery.RepositoryOwner, listing: SponsorsOverviewQuery.SponsorsListing) {
    val navigator = LocalNavigator.current
    val sponsor = { navigator.openInBrowser(navigator.webUrl(Route.Sponsors(login)).orEmpty()) }
    val manage = listing.dashboardUrl.takeIf { owner.onUser?.isViewer == true || owner.onOrganization?.viewerCanAdminister == true }
    val tiers = listing.tiers?.nodes.orEmpty().filterNotNull()
    var isOneTime by rememberSaveable { mutableStateOf(tiers.none { !it.isOneTime }) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "header") {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(owner.avatarUrl, null, size = 64.dp, square = owner.onOrganization != null)
                    Text(
                        "${if (manage == null) "Become a sponsor to " else ""}${(owner.onUser?.name ?: owner.onOrganization?.name)?.ifBlank { null } ?: login}",
                        style = PrimerTheme.typography.titleLarge,
                    )
                }
                if (listing.shortDescription.isNotBlank()) Text(listing.shortDescription, color = PrimerTheme.colors.foreground.muted)
                if (owner.onSponsorable?.isSponsoringViewer == true) Label("Sponsors you", variant = LabelVariant.Sponsors)
                when {
                    manage != null -> Button("Manage on the web", { navigator.openInBrowser(manage) }, Modifier.fillMaxWidth())
                    owner.onSponsorable?.viewerIsSponsoring == true ->
                        Button("Manage sponsorship on the web", sponsor, Modifier.fillMaxWidth(), leadingIcon = Octicons.HeartFill16)
                    else -> Button("Sponsor on the web", sponsor, Modifier.fillMaxWidth(), ButtonVariant.Primary, leadingIcon = Octicons.Heart16)
                }
                listing.activeGoal?.let { Goal(it, login) }
            }
        }
        if (listing.fullDescriptionHTML.isNotBlank()) {
            item(key = "description") { GitHubHtml(listing.fullDescriptionHTML, Modifier.padding(horizontal = 16.dp)) }
        }
        if (tiers.isNotEmpty()) {
            item(key = "tiers") {
                SectionHeader("Select a tier", Modifier.padding(top = 8.dp))
                if (tiers.any { it.isOneTime } && tiers.any { !it.isOneTime }) {
                    SegmentedControl(listOf("Monthly", "One-time"), if (isOneTime) 1 else 0, { isOneTime = it == 1 }, Modifier.padding(horizontal = 16.dp))
                }
            }
            items(tiers.filter { it.isOneTime == isOneTime }, key = { it.id }) { Tier(it, canSelect = manage == null, onSelect = sponsor) }
        }
        val featured = listing.featuredItems.map { it.featureable }
        if (featured.isNotEmpty()) {
            item(key = "featured") { SectionHeader("Featured work", Modifier.padding(top = 8.dp)) }
            items(featured) { item ->
                item.repoFields?.let { RepoRow(it.toItem().summary) }
                item.onUser?.let { UserRow(UserSummary(it.login, it.fullName, it.avatarUrl, it.bio)) }
                Divider()
            }
        }
    }
}

@Composable
private fun Goal(goal: SponsorsOverviewQuery.ActiveGoal, login: String) {
    BorderBox {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(goal.title, style = PrimerTheme.typography.titleSmall)
            ProgressBar(goal.percentComplete / 100f, color = PrimerTheme.colors.background.sponsorsEmphasis)
            Text("${goal.percentComplete}% towards ${login}'s goal", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
            if (!goal.description.isNullOrBlank()) Text(goal.description, style = PrimerTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Tier(tier: SponsorsOverviewQuery.Node, canSelect: Boolean, onSelect: () -> Unit) {
    BorderBox(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tier.name, Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
                if (canSelect) Button("Select", onSelect, size = ButtonSize.Small, trailingIcon = Octicons.LinkExternal16)
            }
            if (tier.descriptionHTML.isNotBlank()) GitHubHtml(tier.descriptionHTML, compact = true)
        }
    }
}
