package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.code.CodeBlock
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import kotlinx.coroutines.launch

/** The first tab of a gist: what it is about, followed by its files. */
@Composable
internal fun GistFiles(gist: GistDetails, model: GistModel, listState: LazyListState, onOpenFile: (GistFile) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = HEADER_KEY) { GistHeader(gist, model, listState) }
        items(gist.files, key = { it.name }) { file -> FileCard(file, model) { onOpenFile(file) } }
    }
}

// Files can't have a slash in their name.
private const val HEADER_KEY = "/header"

@Composable
private fun GistHeader(gist: GistDetails, model: GistModel, listState: LazyListState) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(gist.owner.avatarUrl, null, size = 36.dp, onClick = { navigator.navigate(Route.User(gist.owner.login)) })
            Column(Modifier.weight(1f)) {
                Text(
                    gistHeading(gist.owner.login, gist.title),
                    Modifier.clickable { navigator.navigate(Route.User(gist.owner.login)) },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Created ${gist.createdAt.relativeTime()} · Last active ${gist.updatedAt.relativeTime()}",
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            if (!gist.isPublic) Label("Secret", variant = LabelVariant.Muted)
        }
        if (gist.isFork) ForkedFrom(model)
        if (gist.description != null) SelectionContainer { Text(gist.description, style = PrimerTheme.typography.bodyLarge) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                text = if (gist.hasStarred) "Starred" else "Star",
                onClick = model::toggleStar,
                leadingIcon = if (gist.hasStarred) Octicons.StarFill16 else Octicons.Star16,
                count = gist.stars,
            )
            if (!gist.isMine) {
                Button(
                    text = "Fork",
                    onClick = { model.fork { navigator.navigate(Route.Gist(it)) } },
                    leadingIcon = Octicons.RepoForked16,
                    count = gist.forks,
                    loading = GistModel.FORK in running,
                )
            }
            if (gist.files.size > 2) FileJump(gist.files, listState)
        }
    }
}

@Composable
private fun ForkedFrom(model: GistModel) {
    val navigator = LocalNavigator.current
    val parent by model.forkedFrom.state.collectAsStateWithLifecycle()
    val source = parent.valueOrNull ?: return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Octicon(Octicons.RepoForked16, null, tint = PrimerTheme.colors.foreground.muted)
        Text("Forked from", color = PrimerTheme.colors.foreground.muted)
        LinkText("${source.owner.login}/${source.name.take(12)}", { navigator.navigate(Route.Gist(source.name)) })
    }
}

/** Leads to one of many files without scrolling past all others. */
@Composable
private fun FileJump(files: List<GistFile>, listState: LazyListState) {
    val scope = rememberCoroutineScope()
    val items = files.mapIndexed { index, file -> MenuItem(file.name, file.icon) { scope.launch { listState.animateScrollToItem(index + 1) } } }
    ActionMenu(items) { open -> Button(plural(files.size, "file"), open, trailingIcon = Octicons.TriangleDown16) }
}

private val GistFile.icon
    get() = when {
        isImage -> Octicons.FileMedia16
        text == null -> Octicons.FileBinary16
        else -> Octicons.FileCode16
    }

@Composable
private fun FileCard(file: GistFile, model: GistModel, onOpen: () -> Unit) {
    var showSource by rememberSaveable { mutableStateOf(false) }
    BorderBox(
        header = {
            Octicon(file.icon, null, tint = PrimerTheme.colors.foreground.muted)
            Column(Modifier.weight(1f).clickable(enabled = file.text != null, onClick = onOpen)) {
                Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(
                    listOfNotNull(file.language, formatBytes(file.size.toLong()).takeIf { file.size > 0 }).joinToString(" · "),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            if (file.isMarkdown) {
                val icon = if (showSource) Octicons.Eye16 else Octicons.Code16
                IconButton(icon, if (showSource) "Show preview" else "Show source", { showSource = !showSource }, iconSize = 16.dp)
            }
            FileMenu(file, model, onOpen)
        },
    ) {
        when {
            file.isImage -> AsyncImage(file.rawUrl, file.name, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
            file.text == null -> BinaryFile { model.download(file) }
            file.isMarkdown && !showSource -> MarkdownDocument(model.documentOf(file))
            else -> CodeExcerpt(file, onOpen)
        }
    }
}

@Composable
internal fun FileMenu(file: GistFile, model: GistModel, onOpen: (() -> Unit)?) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val items = buildList {
        if (file.text != null) {
            if (onOpen != null) add(MenuItem("View full screen", Octicons.ScreenFull16, onClick = onOpen))
            add(MenuItem("Copy contents", Octicons.Copy16) { model.withFullText(file) { copy(it, "${file.name} copied") } })
        }
        add(MenuItem("Copy link to raw file", Octicons.Link16) { copy(file.rawUrl, "Link copied") })
        add(MenuItem("Download", Octicons.Download16) { model.download(file) })
        add(MenuItem("Open raw file in browser", Octicons.LinkExternal16) { navigator.openInBrowser(file.rawUrl) })
    }
    ActionMenu(items) { open -> KebabButton(open, contentDescription = "More options for ${file.name}") }
}

@Composable
private fun BinaryFile(onDownload: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Text("This file can't be displayed.", color = PrimerTheme.colors.foreground.muted)
        Button("Download", onDownload, leadingIcon = Octicons.Download16)
    }
}

@Composable
private fun MarkdownDocument(document: Loader<String>) {
    val state by document.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) }
        is LoadState.Failed -> Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(current.error.message, color = PrimerTheme.colors.foreground.muted)
            Button("Try again", document::refresh)
        }
        is LoadState.Loaded -> SelectionContainer { GitHubHtml(current.value, Modifier.fillMaxWidth().padding(16.dp)) }
    }
}

/** Laying out thousands of lines inside another list would be slow, so long files continue on a screen of their own. */
@Composable
private fun CodeExcerpt(file: GistFile, onOpen: () -> Unit) {
    val text = file.text.orEmpty()
    val excerpt = remember(text) { text.excerpt() }
    CodeBlock(excerpt, file.language)
    if (excerpt.length < text.trimEnd().length || file.isTruncated) {
        Divider()
        val label = if (file.isTruncated) "View whole file" else "View all ${formatNumber(remember(text) { text.trimEnd().lines().size })} lines"
        Box(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(12.dp), Alignment.Center) {
            Text(label, style = PrimerTheme.typography.button, color = PrimerTheme.colors.foreground.link)
        }
    }
}

private const val EXCERPT_LINES = 120
private const val EXCERPT_CHARACTERS = 12_000

private fun String.excerpt(): String = trimEnd().take(EXCERPT_CHARACTERS).lineSequence().take(EXCERPT_LINES).joinToString("\n")
