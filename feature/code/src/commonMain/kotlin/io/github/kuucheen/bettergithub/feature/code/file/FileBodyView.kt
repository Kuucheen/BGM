package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.CodeMatch
import io.github.kuucheen.bettergithub.core.code.CodeView
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.ReadmePlace
import io.github.kuucheen.bettergithub.core.markup.ReadmePlaceholder
import io.github.kuucheen.bettergithub.core.markup.readme
import io.github.kuucheen.bettergithub.core.markup.rememberReadme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.Submodule
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.code.shared.SubmoduleTarget
import io.github.kuucheen.bettergithub.feature.code.shared.parentPath
import io.github.kuucheen.bettergithub.feature.code.shared.submoduleTarget
import org.koin.compose.koinInject

/** The file itself, in the form that suits its type. */
@Composable
fun FileBodyView(model: FileModel, file: FileContent, view: FileViewState, currentMatch: CodeMatch?) {
    val navigator = LocalNavigator.current
    val location = file.location
    val host = koinInject<GitHubClient>().host.name
    when (val body = file.body) {
        is FileBody.Text -> if (view.preview && file.kind.hasPreview) Preview(model, file, body.text) else Source(
            file,
            body.text,
            view,
            currentMatch,
        )
        FileBody.Binary -> if (file.kind == FileKind.Image) PreviewContent(model.bytes) { ZoomableImage(it, file.name) } else NotShown(model, file)
        FileBody.LongText -> NotShown(model, file, "This file is too big to show here")
        is FileBody.LfsPointer -> NotShown(
            model,
            file,
            "Stored with Git LFS",
            "The real file has ${formatBytes(body.size)}. This repository only contains a pointer to it.",
        )
        is FileBody.Symlink -> {
            val target = resolveSymlink(location.path.parentPath(), body.target)
            Blankslate(
                "Symbolic link",
                description = body.target,
                icon = Octicons.FileSymlinkFile24,
                action = target?.let { { Button("Go to target", { navigator.navigate(Route.File(location.repo, location.ref, it)) }) } },
            )
        }
        FileBody.Folder -> Unit
        is FileBody.Submodule -> Blankslate(
            "Submodule",
            description = body.url,
            icon = Octicons.FileSubmodule24,
            action = submoduleTarget(body.url, body.commit, location.repo, host)?.let { target ->
                {
                    Button("Open repository", {
                        when (target) {
                            is SubmoduleTarget.InApp -> navigator.navigate(target.route)
                            is SubmoduleTarget.Web -> navigator.openInBrowser(target.url)
                        }
                    })
                }
            },
        )
    }
}

@Composable
private fun Source(file: FileContent, text: String, view: FileViewState, currentMatch: CodeMatch?) {
    if (text.isEmpty()) return Blankslate("This file is empty", icon = Octicons.File24)
    CodeView(
        code = text,
        fileName = file.name,
        modifier = Modifier.fillMaxSize(),
        state = view.code,
        selectedLines = view.selectedLines,
        onLineClick = { view.selectedLines = selectLine(view.selectedLines, it) },
        onLineLongClick = { view.selectedLines = it..it },
        searchQuery = view.query,
        currentMatch = currentMatch,
    )
}

@Composable
private fun Preview(model: FileModel, file: FileContent, text: String) {
    val location = file.location
    when (file.kind) {
        FileKind.Svg -> ZoomableImage(remember(text) { text.encodeToByteArray() }, file.name)
        FileKind.Table -> TableView(remember(text) { parseCsv(text, if (fileExtension(file.name) == "tsv") '\t' else ',') })
        FileKind.Notebook -> PreviewContent(model.notebook) { NotebookView(it, location) }
        else -> PreviewContent(model.html, placeholder = { ReadmePlaceholder(Modifier.padding(top = 16.dp)) }) { html ->
            val listState = rememberLazyListState()
            val document = rememberReadme(html, ReadmePlace(listState), location.repo, file.ref, location.path.parentPath())
            LazyColumn(Modifier.fillMaxSize(), listState, contentPadding = PaddingValues(vertical = 16.dp)) {
                if (document != null) readme(document) else item { ReadmePlaceholder() }
            }
        }
    }
}

/** Without pull to refresh of its own, because pulling refreshes the file and with it the preview. */
@Composable
private fun <T> PreviewContent(
    loader: Loader<T>,
    placeholder: @Composable () -> Unit = { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { Spinner() } },
    content: @Composable (T) -> Unit,
) {
    val state by loader.state.collectAsStateWithLifecycle()
    when (val current = state) {
        LoadState.Loading -> placeholder()
        is LoadState.Failed -> ErrorState(current.error, loader::refresh)
        is LoadState.Loaded -> content(current.value)
    }
}

/** Stands in for files the app has no viewer for. */
@Composable
private fun NotShown(
    model: FileModel,
    file: FileContent,
    title: String = "This file can't be shown here",
    description: String = formatBytes(file.size),
) {
    val navigator = LocalNavigator.current
    Blankslate(title, description = description, icon = Octicons.FileBinary24) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Download", { model.download(file) }, leadingIcon = Octicons.Download16, variant = ButtonVariant.Primary)
            rawUrl(navigator, file)?.let { url ->
                Button("View raw", { navigator.openInBrowser(url) }, leadingIcon = Octicons.LinkExternal16)
            }
        }
    }
}

/** The address of the bare file. Browsers know how to show PDF files and videos. */
fun rawUrl(navigator: Navigator, file: FileContent): String? =
    navigator.webUrl(Route.Repo(file.location.repo))?.let { "$it/raw/${file.commit}/${file.location.path.encodePath()}" }
