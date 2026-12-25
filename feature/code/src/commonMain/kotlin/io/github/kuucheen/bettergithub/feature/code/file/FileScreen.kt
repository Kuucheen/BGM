package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.linesOf
import io.github.kuucheen.bettergithub.core.code.rememberCodeMatches
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.blame.Blame
import io.github.kuucheen.bettergithub.feature.code.shared.Breadcrumbs
import io.github.kuucheen.bettergithub.feature.code.shared.CollapsingHeader
import io.github.kuucheen.bettergithub.feature.code.shared.FindBar
import io.github.kuucheen.bettergithub.feature.code.shared.LatestCommit
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefButton
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun FileScreen(start: Location, lines: IntRange?, model: FileModel = koinViewModel { parametersOf(start) }) {
    val navigator = LocalNavigator.current
    val state by model.file.state.collectAsStateWithLifecycle()
    val file = state.valueOrNull
    val location = file?.location ?: start
    val view = rememberFileViewState(lines, startsWithPreview = fileKind(start.name).hasPreview && lines == null)
    val text = (file?.body as? FileBody.Text)?.text
    val matches = rememberCodeMatches(text.orEmpty(), view.query)
    ShowMessages(model)
    LaunchedEffect(file?.body) {
        if (file?.body == FileBody.Folder) navigator.replace(Route.Tree(location.repo, location.ref, location.path))
    }
    Column {
        TopBar(
            title = location.name,
            subtitle = "${location.repo}",
            onBack = navigator::back,
            actions = { if (file != null) FileToolbar(model, file, view) },
        )
        if (view.finding) {
            FindBar(
                query = view.query,
                onQueryChange = {
                    view.query = it
                    view.currentMatch = 0
                },
                matches = matches.size,
                current = view.currentMatch,
                onMove = { view.currentMatch = it },
                onClose = view::stopFinding,
            )
        }
        LoadContent(model.file, Modifier.weight(1f)) { loaded ->
            CollapsingHeader({ if (!view.finding) FileHeader(loaded, view) }) {
                FileBodyView(model, loaded, view, matches.getOrNull(view.currentMatch))
            }
        }
        val selected = view.selectedLines
        if (file != null && text != null && selected != null && !view.preview) SelectionBar(
            file,
            text,
            selected,
        ) { view.selectedLines = null }
    }
    if (file != null) FileDialogs(model, file, view)
}

/** Where the file is, its last commit, and how it is shown. */
@Composable
private fun FileHeader(file: FileContent, view: FileViewState) {
    val navigator = LocalNavigator.current
    val location = file.location
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            RefButton(location.repo, file.ref, { navigator.replace(Route.File(location.repo, it, location.path)) })
            Breadcrumbs(location, { navigator.navigate(Route.Tree(location.repo, location.ref, it)) }, Modifier.weight(1f))
        }
        file.lastCommit?.let { LatestCommit(location, it) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            Arrangement.spacedBy(12.dp),
            Alignment.CenterVertically,
        ) {
            if (file.body is FileBody.Text) ViewSwitch(file, view)
            Text(
                file.facts(),
                Modifier.weight(1f),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Divider()
    }
}

@Composable
private fun ViewSwitch(file: FileContent, view: FileViewState) {
    val navigator = LocalNavigator.current
    val location = file.location
    val options = if (file.kind.hasPreview) listOf("Preview", "Code", "Blame") else listOf("Code", "Blame")
    SegmentedControl(options, options.indexOf(if (view.preview) "Preview" else "Code"), { index ->
        if (options[index] == "Blame") {
            navigator.navigate(Route.Blame(location.repo, location.ref, location.path))
        } else {
            view.preview = options[index] == "Preview"
        }
    })
}

/** `120 lines · 3.4 KB`, as above every file on github.com. */
private fun FileContent.facts(): String {
    val lines = (body as? FileBody.Text)?.text?.let { text ->
        text.count { it == '\n' } + if (text.endsWith('\n') || text.isEmpty()) 0 else 1
    }
    return listOfNotNull(lines?.let { plural(it, "line") }, formatBytes(size)).joinToString(" · ")
}

/** What can be done with the selected lines. */
@Composable
private fun SelectionBar(file: FileContent, text: String, lines: IntRange, onClose: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val repo = file.location.repo
    val hasIssues = rememberRepoHeader(repo)?.let { it.hasIssues && !it.isArchived } == true
    val permalink = navigator.webUrl(Route.File(repo, file.commit, file.location.path, lines.first, lines.last.takeIf { it > lines.first }))
    Column(Modifier.background(PrimerTheme.colors.component.overlayBg).navigationBarsPadding()) {
        Divider(color = PrimerTheme.colors.border.default)
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lineLabel(lines), Modifier.weight(1f), style = PrimerTheme.typography.titleSmall, maxLines = 1)
            IconButton(Octicons.Copy16, "Copy lines", { copy(linesOf(text, lines), "Copied the lines") }, iconSize = 16.dp)
            if (permalink != null) {
                IconButton(Octicons.Link16, "Copy permalink", { copy(permalink, "Copied the permalink") }, iconSize = 16.dp)
                if (hasIssues) {
                    IconButton(
                        Octicons.IssueOpened16,
                        "Reference in new issue",
                        { navigator.navigate(Route.NewIssue(repo, body = "$permalink\n")) },
                        iconSize = 16.dp,
                    )
                }
                IconButton(Octicons.ShareAndroid16, "Share", { navigator.share(permalink) }, iconSize = 16.dp)
            }
            IconButton(Octicons.X16, "Clear selection", onClose, iconSize = 16.dp)
        }
    }
}
