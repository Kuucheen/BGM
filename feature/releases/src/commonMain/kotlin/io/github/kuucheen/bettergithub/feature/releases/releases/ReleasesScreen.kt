package io.github.kuucheen.bettergithub.feature.releases.releases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionBar
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import io.github.kuucheen.bettergithub.feature.releases.graphql.ReleasesQuery
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val PAGE_SIZE = 10

/** Longer release notes are cut off in the list, so that one release doesn't bury all the others. */
private val MaxNotesHeight = 360.dp

class ReleasesModel(private val repo: RepoId, private val github: GitHubClient, changes: ReleaseChanges) : ScreenModel() {
    val releases: Pager<ReleaseInfo> = pager(ReleaseInfo::id) { cursor ->
        val page = github.query(
            ReleasesQuery(repo.owner, repo.name, PAGE_SIZE, cursor),
        ).repository?.releases ?: throw GitHubException.NotFound()
        Page(
            items = page.nodes.orEmpty().mapNotNull { it?.releaseFields?.toInfo() },
            nextCursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            totalCount = page.totalCount,
        )
    }

    init {
        changes.of("$repo").onEach { releases.refresh() }.launchIn(viewModelScope)
    }

    fun toggleReaction(release: ReleaseInfo, reaction: Reaction) {
        if (release.id in running.value) return
        replace(release.toggled(reaction))
        action(release.id, onError = { replace(release) }) { github.toggleReaction(release, reaction) }
    }

    private fun replace(release: ReleaseInfo) = releases.update { all -> all.map { if (it.id == release.id) release else it } }
}

@Composable
fun ReleasesScreen(repo: RepoId, model: ReleasesModel = koinViewModel(key = "releases:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        ReleasesTopBar(repo, isTags = false) {
            if (canWrite) IconButton(Octicons.Plus24, "Draft a new release", { navigator.navigate(Route.EditRelease(repo)) })
        }
        PagedList(
            model.releases,
            key = ReleaseInfo::id,
            contentPadding = PaddingValues(vertical = 8.dp),
            dividers = false,
            empty = { NoReleases(repo, canWrite) },
        ) { release -> ReleaseCard(repo, release) { model.toggleReaction(release, it) } }
    }
}

/** The bar and the two tabs that releases and tags share on github.com. */
@Composable
internal fun ReleasesTopBar(repo: RepoId, isTags: Boolean, actions: @Composable () -> Unit = {}) {
    val navigator = LocalNavigator.current
    TopBar(if (isTags) "Tags" else "Releases", subtitle = "$repo", onBack = navigator::back, divider = false) { actions() }
    UnderlineNav(
        tabs = listOf(NavTab("Releases", Octicons.Package16), NavTab("Tags", Octicons.Tag16)),
        selectedIndex = if (isTags) 1 else 0,
        onSelect = { index -> if (index == 1 != isTags) navigator.replace(if (index == 1) Route.Tags(repo) else Route.Releases(repo)) },
    )
}

@Composable
private fun NoReleases(repo: RepoId, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    Blankslate(
        "There aren't any releases here",
        description = if (canWrite) "Package software with release notes and links to binary files for other people to use." else null,
        icon = Octicons.Tag24,
        action = if (canWrite) ({
            Button(
                "Create a new release", { navigator.navigate(Route.EditRelease(repo)) }, variant = ButtonVariant.Primary,
            )
        }) else null,
    )
}

@Composable
private fun ReleaseCard(repo: RepoId, release: ReleaseInfo, onReact: (Reaction) -> Unit) {
    val navigator = LocalNavigator.current
    val open = { navigator.navigate(Route.Release(repo, release.tag)) }
    BorderBox(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = open).padding(16.dp), Arrangement.spacedBy(8.dp)) {
            ReleaseTitle(release, PrimerTheme.typography.titleMedium)
            ReleaseFacts(repo, release)
        }
        if (release.html.isNotBlank()) {
            Divider()
            Notes(repo, release, open)
        }
        if (release.contributors.isNotEmpty()) {
            Divider()
            Contributors(release, Modifier.padding(16.dp))
        }
        Divider()
        // The two archives with the source code are always there.
        NavigationRow("Assets", Octicons.Package16, open, count = release.assetCount + 2)
        if (release.canReact || release.reactions.any { it.count > 0 }) {
            Divider()
            ReactionBar(release.reactions, onReact.takeIf { release.canReact }, Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        }
    }
}

@Composable
private fun Notes(repo: RepoId, release: ReleaseInfo, onOpen: () -> Unit) {
    var isCut by remember(release.id) { mutableStateOf(false) }
    val limit = with(LocalDensity.current) { MaxNotesHeight.roundToPx() }
    Box(Modifier.fillMaxWidth().heightIn(max = MaxNotesHeight).clipToBounds()) {
        GitHubHtml(
            release.html,
            Modifier.fillMaxWidth().wrapContentHeight(
                Alignment.Top, unbounded = true,
            ).onSizeChanged { isCut = it.height > limit }.padding(16.dp),
            repo = repo,
            ref = release.tag,
        )
    }
    if (isCut) {
        Divider()
        Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 44.dp), Arrangement.Center, Alignment.CenterVertically) {
            Text("Read more", style = PrimerTheme.typography.button, color = PrimerTheme.colors.foreground.link)
        }
    }
}
