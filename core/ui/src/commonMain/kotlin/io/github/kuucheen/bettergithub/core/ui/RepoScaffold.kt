package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryVisibility
import io.github.kuucheen.bettergithub.core.ui.graphql.RepoHeaderQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** Facts about a repository that decide which tabs and buttons its screens show. */
data class RepoHeader(
    val id: String,
    val repo: RepoId,
    val ownerAvatarUrl: String,
    val visibility: RepositoryVisibility,
    val isArchived: Boolean,
    val isTemplate: Boolean,
    val hasIssues: Boolean,
    val hasDiscussions: Boolean,
    val hasProjects: Boolean,
    val hasWiki: Boolean,
    val openIssues: Int,
    val openPulls: Int,
    val defaultBranch: String?,
    val permission: RepositoryPermission?,
) {
    private val canChange get() = !isArchived

    /** May label, assign and close issues and pull requests. */
    val canTriage get() = canChange && permission in setOf(RepositoryPermission.TRIAGE, RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)

    /** May push code, merge and create releases. */
    val canWrite get() = canChange && permission in setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)
    val canMaintain get() = canChange && permission in setOf(RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)
    val canAdminister get() = permission == RepositoryPermission.ADMIN

    val tabs: List<RepoTab>
        get() = RepoTab.entries.filter { tab ->
            when (tab) {
                RepoTab.Issues -> hasIssues
                RepoTab.Discussions -> hasDiscussions
                RepoTab.Projects -> hasProjects
                RepoTab.Wiki -> hasWiki
                RepoTab.Settings -> canAdminister
                else -> true
            }
        }
}

/** Loads the [RepoHeader]. Screens can use it too, to find out what the user may do: `koinViewModel(key = "$repo")`. */
class RepoHeaderModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val header: Loader<RepoHeader> = loader {
        github.cachedQuery(RepoHeaderQuery(repo.owner, repo.name)).map { cached ->
            val data = cached.value.repository ?: throw GitHubException.NotFound()
            Cached(
                RepoHeader(
                    id = data.id,
                    repo = RepoId(data.owner.login, data.name),
                    ownerAvatarUrl = data.owner.avatarUrl,
                    visibility = data.visibility,
                    isArchived = data.isArchived,
                    isTemplate = data.isTemplate,
                    hasIssues = data.hasIssuesEnabled,
                    hasDiscussions = data.hasDiscussionsEnabled,
                    hasProjects = data.hasProjectsEnabled,
                    hasWiki = data.hasWikiEnabled,
                    openIssues = data.issues.totalCount,
                    openPulls = data.pullRequests.totalCount,
                    defaultBranch = data.defaultBranchRef?.name,
                    permission = data.viewerPermission,
                ),
                cached.isFresh,
            )
        }
    }
}

/** The [RepoHeader] of [repo], or null while it is loading for the first time. */
@Composable
fun rememberRepoHeader(repo: RepoId): RepoHeader? {
    val model = koinViewModel<RepoHeaderModel>(key = "header:$repo") { parametersOf(repo) }
    val state by model.header.state.collectAsStateWithLifecycle()
    return state.valueOrNull
}

/** The part of a repository's tab row that survives replacing one tab with another at the same stack position. */
class RepoTabBarState {
    internal var header: RepoHeader? = null
    internal var offset = 0
}

/** Provided for the lifetime of a repository visit, separately for each app tab. */
val LocalRepoTabBarState = staticCompositionLocalOf<RepoTabBarState?> { null }

/**
 * The frame around the main screens of a repository: its name and the row of tabs known from github.com.
 * Detail screens, such as a single issue, use a plain [TopBar] instead.
 */
@Composable
fun RepoScaffold(
    repo: RepoId,
    tab: RepoTab,
    modifier: Modifier = Modifier,
    menu: List<MenuItem> = emptyList(),
    actions: @Composable RowScope.() -> Unit = {},
    floatingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    val bar = LocalRepoTabBarState.current
    val scroll = rememberScrollState(bar?.offset ?: 0)
    // Keep the same tab widths while the new screen loads its own header and permissions.
    val header = rememberRepoHeader(repo) ?: bar?.header
    // Renamed and transferred repositories continue under their new name, as on github.com.
    val current = header?.repo ?: repo
    val tabs = header?.tabs ?: (listOf(RepoTab.Code, RepoTab.Issues, RepoTab.Pulls, RepoTab.Actions) + tab).distinct().sorted()
    Column(modifier.fillMaxSize()) {
        TopBar(
            title = current.name,
            subtitle = current.owner,
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.User(current.owner)) },
            divider = false,
            actions = {
                actions()
                val search = { navigator.navigate(Route.Search("repo:$current ", startEditing = true)) }
                if (tab == RepoTab.Code) IconButton(Octicons.Search24, "Search this repository", search)
                val webUrl = navigator.webUrl(tab.route(current))
                val common = buildList {
                    if (tab != RepoTab.Code) {
                        add(MenuItem("Search this repository", Octicons.Search16, startsGroup = menu.isNotEmpty(), onClick = search))
                    }
                    if (webUrl != null) {
                        val separate = isEmpty() && menu.isNotEmpty()
                        add(MenuItem("Share", Octicons.ShareAndroid16, startsGroup = separate) { navigator.share(webUrl) })
                        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(webUrl) })
                    }
                }
                ActionMenu(menu + common) { open -> KebabButton(open) }
            },
        )
        UnderlineNav(
            tabs = tabs.map { NavTab(it.title, it.icon, header?.count(it)) },
            selectedIndex = tabs.indexOf(tab),
            scroll = scroll,
            animateScroll = false,
            onSelect = { index ->
                val next = tabs[index]
                if (next != tab) {
                    bar?.header = header
                    bar?.offset = scroll.value
                    navigator.openTab(next, current)
                }
            },
        )
        Box(Modifier.fillMaxWidth().weight(1f)) {
            content()
            if (floatingAction != null) Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) { floatingAction() }
        }
    }
}

/** Settings don't show the tabs, so going back is the only way from there to the rest of the repository. */
private fun Navigator.openTab(tab: RepoTab, repo: RepoId) {
    if (tab == RepoTab.Settings) navigate(tab.route(repo)) else replace(tab.route(repo))
}

private fun RepoHeader.count(tab: RepoTab): Int? = when (tab) {
    RepoTab.Issues -> openIssues
    RepoTab.Pulls -> openPulls
    else -> null
}

val RepoTab.title: String get() = if (this == RepoTab.Pulls) "Pull requests" else name

val RepoTab.icon
    get() = when (this) {
        RepoTab.Code -> Octicons.Code16
        RepoTab.Issues -> Octicons.IssueOpened16
        RepoTab.Pulls -> Octicons.GitPullRequest16
        RepoTab.Discussions -> Octicons.CommentDiscussion16
        RepoTab.Actions -> Octicons.Play16
        RepoTab.Projects -> Octicons.Table16
        RepoTab.Wiki -> Octicons.Book16
        RepoTab.Security -> Octicons.Shield16
        RepoTab.Insights -> Octicons.Graph16
        RepoTab.Settings -> Octicons.Gear16
    }

fun RepoTab.route(repo: RepoId): Route = when (this) {
    RepoTab.Code -> Route.Repo(repo)
    RepoTab.Issues -> Route.Issues(repo)
    RepoTab.Pulls -> Route.Pulls(repo)
    RepoTab.Discussions -> Route.Discussions(repo)
    RepoTab.Actions -> Route.Actions(repo)
    RepoTab.Projects -> Route.RepoProjects(repo)
    RepoTab.Wiki -> Route.Wiki(repo)
    RepoTab.Security -> Route.Security(repo)
    RepoTab.Insights -> Route.Insights(repo)
    RepoTab.Settings -> Route.RepoSettings(repo)
}

val uiModule = module {
    single { ImageSizes(get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    viewModel { parameters -> RepoHeaderModel(parameters.get(), get()) }
}
