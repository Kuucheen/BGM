package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.ReadmePlace
import io.github.kuucheen.bettergithub.core.markup.readme
import io.github.kuucheen.bettergithub.core.markup.rememberReadme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.core.ui.rememberTabListState
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The profile of a person or an organization. Without a [login] it is the user's own, which is one of the app's main tabs. */
@Composable
fun ProfileScreen(login: String?, model: ProfileModel = koinViewModel { parametersOf(login) }) {
    val navigator = LocalNavigator.current
    val state by model.profile.state.collectAsStateWithLifecycle()
    val profile = state.valueOrNull
    ShowMessages(model)
    Column {
        if (login == null) {
            OwnTopBar(profile)
        } else {
            TopBar(profile?.login ?: login, onBack = navigator::back) {
                IconButton(Octicons.ShareAndroid16, "Share", { navigator.webUrl(Route.User(login))?.let(navigator::share) }, iconSize = 18.dp)
                if (profile != null) ProfileMenu(profile, model)
            }
        }
        when (val current = state) {
            LoadState.Loading -> ProfilePlaceholder()
            is LoadState.Failed -> ErrorState(current.error, model.profile::refresh)
            is LoadState.Loaded -> Refreshable(current.refreshing, model::refresh) {
                ProfileContent(current.value, model, isTab = login == null)
            }
        }
    }
}

@Composable
private fun OwnTopBar(profile: Profile?) {
    val navigator = LocalNavigator.current
    TopBar(profile?.login ?: "Profile") {
        if (profile != null) {
            IconButton(Octicons.ShareAndroid16, "Share", { navigator.webUrl(Route.User(profile.login))?.let(navigator::share) }, iconSize = 18.dp)
        }
        IconButton(Octicons.ArrowSwitch16, "Switch account", { navigator.navigate(Route.Accounts) }, iconSize = 18.dp)
        IconButton(Octicons.Gear16, "Settings", { navigator.navigate(Route.Settings) }, iconSize = 18.dp)
    }
}

@Composable
private fun ProfileContent(profile: Profile, model: ProfileModel, isTab: Boolean) {
    val navigator = LocalNavigator.current
    val listState = if (isTab) rememberTabListState(Route.Me) else rememberLazyListState()
    val readme by model.readme.state.collectAsStateWithLifecycle()
    val document = readme.valueOrNull?.let {
        rememberReadme(it.html, ReadmePlace(listState, entriesBefore = 3), it.repo, path = it.path, onProfile = true)
    }
    val tabs = profile.tabs()
    val showsActivity = !profile.isOrganization
    val activity = if (showsActivity) model.activity.state.collectAsStateWithLifecycle().value else null
    val contributions = if (showsActivity) model.contributions.state.collectAsStateWithLifecycle().value else null
    if (showsActivity) LoadMoreEffect(listState, model.activity)
    LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "header") {
            profile.person?.let { PersonHeader(it, model) }
            profile.organization?.let { OrganizationHeader(it, model) }
        }
        item(key = "tabs") {
            UnderlineNav(
                tabs = listOf(NavTab("Overview", if (profile.isOrganization) Octicons.Home16 else Octicons.Book16)) + tabs.map { it.first },
                selectedIndex = 0,
                onSelect = { index -> tabs.getOrNull(index - 1)?.let { navigator.navigate(it.second) } },
                background = PrimerTheme.colors.background.default,
            )
            Divider(color = PrimerTheme.colors.border.default)
        }
        if (document != null) {
            item(key = "readme") { ReadmeTitle(readme.valueOrNull!!, isOwn = profile.person?.isViewer == true) }
            readme(document)
        }
        item(key = "pinned") { PinnedSection(profile) }
        profile.organization?.let { organization ->
            item(key = "people") { OrganizationPeople(organization) }
            item(key = "languages") { TopLanguages(organization) }
        }
        if (contributions != null && activity != null) {
            item(key = "contributions") { ContributionSection(contributions, model) }
            if (contributions.valueOrNull?.activeMonths.orEmpty().isNotEmpty()) {
                item(key = "activity") { SectionHeader("Contribution activity", Modifier.padding(top = 8.dp)) }
                pagedItems(activity, model.activity::retry, key = { "${it.start}" }, dividers = false, placeholder = { SkeletonList(rows = 3) }, empty = {}) {
                    ActivityMonthView(it)
                }
            }
        }
    }
}

@Composable
private fun ReadmeTitle(readme: Readme, isOwn: Boolean) {
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        LinkText(if (readme.path.isEmpty()) "${readme.repo.name} / README.md" else "README.md", { navigator.navigate(Route.Repo(readme.repo)) }, muted = true)
        if (isOwn) {
            IconButton(Octicons.Pencil16, "Edit README", { navigator.navigate(Route.EditFile(readme.repo, null, "README.md")) }, iconSize = 16.dp)
        }
    }
}

/** The pages next to the overview, in the order of github.com, with the screens they lead to. */
private fun Profile.tabs(): List<Pair<NavTab, Route>> {
    person?.let { person ->
        val all = person.isViewer
        return listOfNotNull(
            NavTab("Repositories", Octicons.Repo16, person.repositories.totalCount) to Route.UserRepos(login),
            NavTab("Projects", Octicons.Table16, person.projectsV2.totalCount) to Route.UserProjects(login),
            NavTab("Packages", Octicons.Package16, person.packages.totalCount) to Route.Packages(login),
            NavTab("Stars", Octicons.Star16, person.starredRepositories.totalCount) to Route.UserStars(login),
            (NavTab("Gists", Octicons.CodeSquare16, person.gists.totalCount) to Route.Gists(login)).takeIf { all || person.gists.totalCount > 0 },
            (NavTab("Organizations", Octicons.Organization16, person.organizations.totalCount) to Route.Organizations(login))
                .takeIf { person.organizations.totalCount > 0 },
            (NavTab("Sponsoring", Octicons.Heart16, person.sponsoring.totalCount) to Route.Sponsors(login))
                .takeIf { all || person.sponsoring.totalCount > 0 },
        )
    }
    val organization = organization!!
    return listOfNotNull(
        NavTab("Repositories", Octicons.Repo16, organization.repositories.totalCount) to Route.UserRepos(login),
        NavTab("Projects", Octicons.Table16, organization.projectsV2.totalCount) to Route.UserProjects(login),
        NavTab("Packages", Octicons.Package16, organization.packages.totalCount) to Route.Packages(login),
        (NavTab("Teams", Octicons.People16, organization.teams.totalCount) to Route.OrgTeams(login)).takeIf { organization.viewerIsAMember },
        NavTab("People", Octicons.Person16, organization.membersWithRole.totalCount) to Route.OrgPeople(login),
        (NavTab("Sponsoring", Octicons.Heart16, organization.sponsoring.totalCount) to Route.Sponsors(login))
            .takeIf { organization.sponsoring.totalCount > 0 },
        (NavTab("Settings", Octicons.Gear16) to Route.OrgSettings(login)).takeIf { organization.viewerCanAdminister },
    )
}

@Composable
private fun ProfilePlaceholder() {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            SkeletonBox(Modifier.size(80.dp), RoundedCornerShape(40.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBox(Modifier.width(180.dp).height(22.dp))
                SkeletonText(width = 110.dp)
            }
        }
        SkeletonBox(Modifier.fillMaxWidth().height(36.dp), PrimerShape)
        listOf(0.9f, 0.6f, 0.7f).forEach { SkeletonBox(Modifier.fillMaxWidth(it).height(14.dp)) }
        SkeletonBox(Modifier.fillMaxWidth().height(140.dp), PrimerShape)
    }
}
