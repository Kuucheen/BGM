package io.github.kuucheen.bettergithub.feature.code.find

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.code.shared.shortRef
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun FindFileScreen(repo: RepoId, ref: String?, model: FindFileModel = koinViewModel { parametersOf(repo, ref) }) {
    val navigator = LocalNavigator.current
    val query by model.query.collectAsStateWithLifecycle()
    val results by model.results.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val open = { path: String -> navigator.navigate(Route.File(repo, ref, path)) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    ShowMessages(model)
    Column {
        TopBar("Go to file", subtitle = if (ref == null) "$repo" else "$repo · ${shortRef(ref)}", onBack = navigator::back)
        SearchInput(
            query,
            { model.query.value = it },
            Modifier.padding(16.dp).focusRequester(focus),
            placeholder = "Type a part of the name or path",
            onSearch = { results?.firstOrNull()?.let { open(it.path) } },
        )
        Divider()
        LoadContent(model.files) { files -> Results(model, files, query, results, open) }
    }
}

@Composable
private fun Results(model: FindFileModel, files: FileList, query: String, results: List<PathMatch>?, onOpen: (String) -> Unit) {
    val recent by model.recent.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize()) {
        when {
            query.isBlank() -> {
                if (recent.isNotEmpty()) {
                    item { SectionHeader("Recently opened") }
                    items(recent) { PathRow(it, emptyList(), Octicons.History16) { onOpen(it) } }
                }
                item { SectionHeader("All files", count = files.paths.size) }
                items(files.paths) { PathRow(it, emptyList(), Octicons.File16) { onOpen(it) } }
            }
            results?.isEmpty() == true -> item {
                Blankslate(
                    "No files match",
                    description = "Nothing in this repository is called “${query.trim()}”.",
                    icon = Octicons.Search24,
                )
            }
            else -> items(results.orEmpty(), key = { it.path }) { match ->
                PathRow(match.path, match.positions, Octicons.File16) { onOpen(match.path) }
            }
        }
        if (files.incomplete) {
            item {
                Text(
                    "This repository is so large that GitHub only lists its first ${formatNumber(files.paths.size)} files.",
                    Modifier.padding(16.dp),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
    }
}

/** A file name with its folder below. [highlights] are positions in the [path]. */
@Composable
private fun PathRow(path: String, highlights: List<Int>, icon: ImageVector, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    val nameStart = path.lastIndexOf('/') + 1
    ActionListItem(onClick = onClick, leading = { Octicon(icon, null, tint = colors.foreground.muted) }) {
        Text(highlighted(path, highlights, nameStart, path.length), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (nameStart > 0) {
            Text(
                highlighted(path, highlights, 0, nameStart - 1),
                style = PrimerTheme.typography.caption,
                color = colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
    }
}

@Composable
private fun highlighted(path: String, positions: List<Int>, start: Int, end: Int): AnnotatedString {
    val style = SpanStyle(color = PrimerTheme.colors.foreground.accent, fontWeight = FontWeight.SemiBold)
    return remember(path, positions, style) {
        buildAnnotatedString {
            append(path.substring(start, end))
            positions.forEach { if (it in start until end) addStyle(style, it - start, it - start + 1) }
        }
    }
}
