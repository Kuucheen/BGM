package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.ReadmePlace
import io.github.kuucheen.bettergithub.core.markup.readme
import io.github.kuucheen.bettergithub.core.markup.rememberReadme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.shared.Breadcrumbs
import io.github.kuucheen.bettergithub.feature.code.shared.LatestCommit
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefButton
import io.github.kuucheen.bettergithub.feature.code.shared.SubmoduleTarget
import io.github.kuucheen.bettergithub.feature.code.shared.parentPath
import io.github.kuucheen.bettergithub.feature.code.shared.submoduleTarget
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun TreeScreen(start: Location, model: TreeModel = koinViewModel { parametersOf(start) }) {
    val navigator = LocalNavigator.current
    val state by model.folder.state.collectAsStateWithLifecycle()
    val folder = state.valueOrNull
    val location = folder?.location ?: start
    ShowMessages(model)
    LaunchedEffect(folder?.isFile) {
        if (folder?.isFile == true) navigator.replace(Route.File(location.repo, location.ref, location.path))
    }
    Column {
        TopBar(
            title = location.name.ifEmpty { location.repo.name },
            subtitle = if (location.path.isEmpty()) location.repo.owner else "${location.repo}",
            onBack = navigator::back,
            onTitleClick = { navigator.navigate(Route.Repo(location.repo)) },
            actions = {
                IconButton(Octicons.Search16, "Go to file", { navigator.navigate(Route.FindFile(location.repo, location.ref)) })
                if (folder != null) ActionMenu(folderMenu(folder)) { open -> KebabButton(open) }
            },
        )
        LoadContent(model.folder) { FolderContent(model, it) }
    }
}

@Composable
private fun FolderContent(model: TreeModel, folder: Folder) {
    val navigator = LocalNavigator.current
    val host = koinInject<GitHubClient>().host.name
    val lastChanges by model.lastChanges.values.collectAsStateWithLifecycle()
    val readme by model.readme.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val file = readme.valueOrNull
    val document = file?.let {
        rememberReadme(it.html, ReadmePlace(listState, entriesAfter = 1), folder.location.repo, folder.ref, it.path.parentPath())
    }
    LazyColumn(Modifier.fillMaxSize(), listState) {
        item(key = "location") { FolderBar(folder, model) }
        if (folder.isEmptyRepository) {
            item(key = "empty") { EmptyRepository(folder.location) }
            return@LazyColumn
        }
        folder.lastCommit?.let { commit ->
            item(key = "commit") {
                Divider()
                LatestCommit(folder.location, commit)
                Divider()
            }
        }
        items(folder.entries, key = { it.path }) { entry ->
            LaunchedEffect(entry.path, folder.commit) { model.lastChanges.request(entry.path) }
            EntryRow(folder, entry, lastChanges[entry.path]) { navigator.open(folder.location, entry, host) }
            Divider()
        }
        if (file != null) item(key = "readme") { ReadmeTitle(folder, file) }
        if (document != null) {
            readme(document)
            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun Navigator.open(folder: Location, entry: FolderEntry, host: String) {
    when (entry.kind) {
        EntryKind.Folder -> navigate(Route.Tree(folder.repo, folder.ref, entry.path))
        EntryKind.File, EntryKind.Symlink -> navigate(Route.File(folder.repo, folder.ref, entry.path))
        EntryKind.Submodule -> {
            val target = entry.submoduleUrl?.let { submoduleTarget(it, entry.submoduleCommit, folder.repo, host) }
            when (target) {
                is SubmoduleTarget.InApp -> navigate(target.route)
                is SubmoduleTarget.Web -> openInBrowser(target.url)
                null -> Unit
            }
        }
    }
}

/** Which branch and folder is on screen, with everything to go elsewhere. */
@Composable
private fun FolderBar(folder: Folder, model: TreeModel) {
    val navigator = LocalNavigator.current
    val location = folder.location
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        RefButton(location.repo, folder.ref, { navigator.replace(Route.Tree(location.repo, it, location.path)) })
        if (location.path.isEmpty()) {
            Spacer(Modifier.weight(1f))
        } else {
            Breadcrumbs(location, { navigator.navigate(Route.Tree(location.repo, location.ref, it)) }, Modifier.weight(1f))
        }
        AddFileMenu(folder, model)
    }
}

@Composable
private fun EmptyRepository(location: Location) {
    val navigator = LocalNavigator.current
    val canWrite = rememberRepoHeader(location.repo)?.canWrite == true
    Blankslate(
        "This repository is empty",
        description = if (canWrite) "Get started by creating a new file. A README tells others what this is about." else null,
        icon = Octicons.Repo24,
        action = if (canWrite) {
            {
                val newFile = Route.EditFile(location.repo, null, "", isNew = true)
                Button("Create a file", { navigator.navigate(newFile) }, variant = ButtonVariant.Primary)
            }
        } else {
            null
        },
    )
}

@Composable
private fun ReadmeTitle(folder: Folder, readme: Readme) {
    val navigator = LocalNavigator.current
    val location = folder.location
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 4.dp, top = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Octicon(Octicons.Book16, null, tint = PrimerTheme.colors.foreground.muted)
            Text(readme.path.substringAfterLast('/'), Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
            IconButton(
                Octicons.FileCode16,
                "Open file",
                { navigator.navigate(Route.File(location.repo, location.ref, readme.path)) },
                iconSize = 16.dp,
            )
        }
        Divider(Modifier.padding(bottom = 16.dp))
    }
}

@Composable
private fun folderMenu(folder: Folder): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val location = folder.location
    val url = navigator.webUrl(Route.Tree(location.repo, folder.ref, location.path))
    return listOfNotNull(
        MenuItem("History", Octicons.History16) {
            navigator.navigate(Route.Commits(location.repo, location.ref, location.path.ifEmpty { null }))
        },
        MenuItem("Branches", Octicons.GitBranch16) { navigator.navigate(Route.Branches(location.repo)) },
        MenuItem("Compare", Octicons.GitCompare16) { navigator.navigate(Route.Compare(location.repo, folder.defaultBranch, folder.ref)) },
        if (location.path.isEmpty()) null else MenuItem(
            "Copy path",
            Octicons.Copy16,
            startsGroup = true,
        ) { copy(location.path, "Copied the path") },
        MenuItem("Copy permalink", Octicons.Link16, startsGroup = location.path.isEmpty()) {
            navigator.webUrl(Route.Tree(location.repo, folder.commit, location.path))?.let { copy(it, "Copied the permalink") }
        },
        url?.let { MenuItem("Share", Octicons.ShareAndroid16, startsGroup = true) { navigator.share(it) } },
        url?.let { MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(it) } },
    )
}
