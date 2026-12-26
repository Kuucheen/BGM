package io.github.kuucheen.bettergithub.feature.releases.releases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.ReadmePlace
import io.github.kuucheen.bettergithub.core.markup.ReadmePlaceholder
import io.github.kuucheen.bettergithub.core.markup.readme
import io.github.kuucheen.bettergithub.core.markup.rememberReadme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ReactionBar
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.releases.RefPanel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun ReleaseScreen(repo: RepoId, tag: String?) {
    val model = koinViewModel<ReleaseModel>(key = "release:$repo@$tag") { parametersOf(repo, tag) }
    val navigator = LocalNavigator.current
    val state by model.release.state.collectAsStateWithLifecycle()
    val deleted by model.deleted.collectAsStateWithLifecycle()
    val release = state.valueOrNull
    ShowMessages(model)
    LaunchedEffect(deleted) { if (deleted) navigator.back() }
    Column(Modifier.fillMaxSize()) {
        TopBar(release?.tag ?: tag ?: "Latest release", subtitle = "$repo", onBack = navigator::back) {
            if (release != null) ReleaseMenu(repo, release, model)
        }
        when (val current = state) {
            LoadState.Loading -> SkeletonList()
            is LoadState.Failed -> ErrorState(current.error, model::refresh)
            is LoadState.Loaded -> Refreshable(current.refreshing, model::refresh) {
                if (release != null) ReleaseContent(repo, release, model) else TagWithoutRelease(repo, tag.orEmpty(), model)
            }
        }
    }
}

@Composable
private fun ReleaseMenu(repo: RepoId, release: ReleaseInfo, model: ReleaseModel) {
    val navigator = LocalNavigator.current
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    var comparing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val items = buildList {
        if (canWrite) add(MenuItem("Edit", Octicons.Pencil16) { navigator.navigate(Route.EditRelease(repo, release.tag)) })
        add(MenuItem("Compare", Octicons.GitCompare16) { comparing = true })
        add(MenuItem("Share", Octicons.ShareAndroid16, startsGroup = true) { navigator.share(release.url) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(release.url) })
        if (canWrite) add(MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = true) { deleting = true })
    }
    ActionMenu(items) { open -> KebabButton(open) }
    if (comparing) {
        RefPanel(
            "Compare with",
            model.tags,
            selected = null,
            { navigator.navigate(Route.Compare(repo, it, release.tag)) },
            { comparing = false },
        )
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete this release?",
            text = "This removes ${release.title} with its notes and files. The tag ${release.tag} stays.",
            confirmText = "Delete this release",
            onConfirm = { model.delete(release) },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

@Composable
private fun ReleaseContent(repo: RepoId, release: ReleaseInfo, model: ReleaseModel) {
    val listState = rememberLazyListState()
    val notes = rememberReadme(release.html, ReadmePlace(listState, entriesBefore = 1), repo, release.tag)
    LazyColumn(Modifier.fillMaxSize(), listState) {
        item(key = "heading") {
            Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
                ReleaseTitle(release, PrimerTheme.typography.titleLarge)
                ReleaseFacts(repo, release)
                CommitsSinceRelease(repo, release, model)
            }
            Divider(Modifier.padding(bottom = 16.dp))
        }
        if (release.html.isBlank()) {
            item(
                key = "notes",
            ) { Text("No release notes", Modifier.padding(horizontal = 16.dp), color = PrimerTheme.colors.foreground.muted) }
        } else if (notes != null) {
            readme(notes)
        } else {
            item(key = "notes") { ReadmePlaceholder() }
        }
        if (release.contributors.isNotEmpty()) {
            item(key = "contributors") { Contributors(release, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
        }
        item(key = "assets") { Assets(repo, release, model) }
        item(key = "reactions") {
            ReactionBar(
                release.reactions,
                if (release.canReact) ({ model.toggleReaction(release, it) }) else null,
                Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun CommitsSinceRelease(repo: RepoId, release: ReleaseInfo, model: ReleaseModel) {
    val navigator = LocalNavigator.current
    val state by model.commitsSince.state.collectAsStateWithLifecycle()
    val since = state.valueOrNull?.takeIf { it.count > 0 } ?: return
    Text(
        "${formatNumber(since.count)} ${if (since.count == 1) "commit" else "commits"} to ${since.branch} since this release",
        Modifier.clickable { navigator.navigate(Route.Compare(repo, release.tag, since.branch)) }.padding(vertical = 4.dp),
        style = PrimerTheme.typography.bodySmall,
        color = PrimerTheme.colors.foreground.link,
    )
}

@Composable
private fun Assets(repo: RepoId, release: ReleaseInfo, model: ReleaseModel) {
    val navigator = LocalNavigator.current
    val state by model.assets.state.collectAsStateWithLifecycle()
    val files = state.valueOrNull
    BorderBox(
        Modifier.padding(16.dp),
        header = {
            Text("Assets", Modifier.padding(end = 8.dp), style = PrimerTheme.typography.titleSmall)
            CounterLabel(release.assetCount + SourceArchive.entries.size)
        },
    ) {
        if (state is LoadState.Loading && release.assetCount > 0) SkeletonList(rows = minOf(release.assetCount, 6), avatar = false)
        files?.assets.orEmpty().forEach { asset ->
            AssetRow(asset, onDownload = { model.download(asset) })
            Divider()
        }
        if (!release.isDraft) SourceArchives(release.tag, model)
    }
    files?.discussionUrl?.let { url ->
        BorderBox(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            ActionListItem("Join the discussion", icon = Octicons.CommentDiscussion16, onClick = { navigator.openUrl(url) })
        }
    }
}

@Composable
private fun AssetRow(asset: Asset, onDownload: () -> Unit) {
    val copy = rememberCopy()
    val muted = PrimerTheme.colors.foreground.muted
    val menu = listOfNotNull(
        MenuItem("Download", Octicons.Download16, onClick = onDownload),
        MenuItem("Copy link", Octicons.Link16) { copy(asset.browserDownloadUrl) },
        asset.digest?.let { digest ->
            MenuItem(
                "Copy checksum", Octicons.ShieldCheck16, description = digest.shortDigest(),
            ) { copy(digest.substringAfter(':')) }
        },
    )
    ActionListItem(
        onClick = onDownload,
        leading = { Octicon(Octicons.Package16, null, tint = muted) },
        trailing = { ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Options for ${asset.name}") } },
    ) {
        Text(asset.name, color = PrimerTheme.colors.foreground.link, maxLines = 2, overflow = TextOverflow.MiddleEllipsis)
        val downloads = "${formatCount(asset.downloadCount)} ${if (asset.downloadCount == 1) "download" else "downloads"}"
        Text("${formatBytes(asset.size)} · $downloads", style = PrimerTheme.typography.caption, color = muted)
    }
}

/** `sha256:0123456789ab…` */
private fun String.shortDigest(): String = "${substringBefore(':')}:${substringAfter(':').take(12)}…"

@Composable
internal fun SourceArchives(tag: String, model: ReleaseModel) {
    SourceArchive.entries.forEachIndexed { index, archive ->
        if (index > 0) Divider()
        ActionListItem(
            onClick = { model.downloadSource(tag, archive) },
            leading = { Octicon(Octicons.FileZip16, null, tint = PrimerTheme.colors.foreground.muted) },
        ) { Text(archive.title, color = PrimerTheme.colors.foreground.link) }
    }
}

/** What github.com shows for a tag nobody wrote a release for. */
@Composable
private fun TagWithoutRelease(repo: RepoId, tag: String, model: ReleaseModel) {
    val navigator = LocalNavigator.current
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Blankslate("$tag has no release", description = "This tag was created without release notes or files.", icon = Octicons.Tag24) {
                if (canWrite) {
                    Button("Create release from tag", { navigator.navigate(Route.EditRelease(repo, tag)) }, variant = ButtonVariant.Primary)
                } else {
                    Button("Browse files", { navigator.navigate(Route.Tree(repo, tag)) }, leadingIcon = Octicons.Code16)
                }
            }
            BorderBox(Modifier.padding(16.dp)) { SourceArchives(tag, model) }
        }
    }
}
