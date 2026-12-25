package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.push.FileEdit
import io.github.kuucheen.bettergithub.feature.code.push.PushSheet
import io.github.kuucheen.bettergithub.feature.code.push.afterPush
import io.github.kuucheen.bettergithub.feature.code.shared.isSha
import org.koin.compose.koinInject

/** The buttons and the menu in the top bar of a file. */
@Composable
fun FileToolbar(model: FileModel, file: FileContent, view: FileViewState) {
    val navigator = LocalNavigator.current
    val location = file.location
    val header = rememberRepoHeader(location.repo)
    // Without write access GitHub proposes the change from a fork, but old versions can't be edited at all.
    val canEdit = header != null && !header.isArchived && location.ref?.let(::isSha) != true
    val isText = file.body is FileBody.Text
    if (isText) IconButton(Octicons.Search16, "Find in file", view::startFinding)
    if (isText && canEdit) {
        IconButton(Octicons.Pencil16, "Edit file", { navigator.navigate(Route.EditFile(location.repo, file.ref, location.path)) })
    }
    val deletion = MenuItem("Delete file", Octicons.Trash16, danger = true, startsGroup = true) { view.dialog = FileDialog.Delete }
    ActionMenu(readingItems(file, view) + sharingItems(model, file) + listOf(deletion).filter { canEdit }) { open -> KebabButton(open) }
}

@Composable
private fun readingItems(file: FileContent, view: FileViewState): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val location = file.location
    val wrap = koinInject<AppSettings>().codeWrapLines
    val wrapLines by wrap.flow.collectAsStateWithLifecycle()
    val text = (file.body as? FileBody.Text)?.text
    val hasSymbols = remember(text) { text != null && findSymbols(text, file.name).isNotEmpty() }
    return listOfNotNull(
        if (hasSymbols) MenuItem("Symbols", Octicons.CodeSquare16) { view.dialog = FileDialog.Symbols } else null,
        if (text != null && !view.preview) MenuItem(
            "Wrap lines",
            Octicons.Wrap16,
            selected = wrapLines,
        ) { wrap.value = !wrapLines } else null,
        MenuItem("History", Octicons.History16) { navigator.navigate(Route.Commits(location.repo, location.ref, location.path)) },
        MenuItem("Contributors", Octicons.People16) { view.dialog = FileDialog.Contributors },
        text?.let { MenuItem("Copy file", Octicons.Copy16, startsGroup = true) { copy(it, "Copied the file") } },
        MenuItem("Copy path", Octicons.RelFilePath16, startsGroup = text == null) { copy(location.path, "Copied the path") },
        MenuItem("Copy permalink", Octicons.Link16) {
            navigator.webUrl(Route.File(location.repo, file.commit, location.path))?.let { copy(it, "Copied the permalink") }
        },
    )
}

@Composable
private fun sharingItems(model: FileModel, file: FileContent): List<MenuItem> {
    val navigator = LocalNavigator.current
    val location = file.location
    val url = navigator.webUrl(Route.File(location.repo, file.ref, location.path))
    val isGitHubCom = koinInject<GitHubClient>().host.name == "github.com"
    return listOfNotNull(
        MenuItem("Download", Octicons.Download16, startsGroup = true) { model.download(file) },
        rawUrl(navigator, file)?.let { MenuItem("View raw", Octicons.File16) { navigator.openInBrowser(it) } },
        if (isGitHubCom) {
            MenuItem("Open in github.dev", Octicons.Vscode16) {
                navigator.openInBrowser("https://github.dev/${location.repo}/blob/${file.ref}/${location.path.encodePath()}")
            }
        } else {
            null
        },
        url?.let { MenuItem("Share", Octicons.ShareAndroid16, startsGroup = true) { navigator.share(it) } },
        url?.let { MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(it) } },
    )
}

@Composable
fun FileDialogs(model: FileModel, file: FileContent, view: FileViewState) {
    val navigator = LocalNavigator.current
    val location = file.location
    val close = { view.dialog = null }
    when (view.dialog) {
        FileDialog.Symbols -> {
            val text = (file.body as? FileBody.Text)?.text.orEmpty()
            SymbolsSheet(
                symbols = remember(text) { findSymbols(text, file.name) },
                onSelect = { symbol ->
                    view.preview = false
                    view.selectedLines = symbol.line..symbol.line
                },
                onDismiss = close,
            )
        }
        FileDialog.Contributors -> ContributorsSheet(model, close)
        FileDialog.Delete -> PushSheet(
            repo = location.repo,
            branch = file.ref,
            base = file.commit,
            edits = remember(file) { listOf(FileEdit(location.path, content = null, basedOn = file.blob)) },
            onDismiss = close,
            onPushed = { result -> navigator.afterPush(location.repo, result) { navigator.back() } },
        )
        null -> Unit
    }
}

@Composable
private fun ContributorsSheet(model: FileModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    BottomSheet(onDismiss, "Contributors", scrollable = false) {
        LoadContent(model.contributors, Modifier.height(420.dp)) { contributors ->
            LazyColumn(Modifier.fillMaxWidth()) {
                items(contributors) { (person, commits) ->
                    ActionListItem(
                        onClick = person.login?.let { login ->
                            {
                                onDismiss()
                                navigator.navigate(Route.User(login))
                            }
                        },
                        leading = { Avatar(person.avatarUrl, null, size = 24.dp) },
                        trailing = {
                            Text(
                                plural(commits, "commit"),
                                style = PrimerTheme.typography.caption,
                                color = PrimerTheme.colors.foreground.muted,
                            )
                        },
                    ) { Text(person.displayName) }
                }
            }
        }
    }
}
