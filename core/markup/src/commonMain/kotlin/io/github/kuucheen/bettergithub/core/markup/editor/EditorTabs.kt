package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import org.koin.compose.koinInject

@Composable
internal fun EditorTabs(isPreview: Boolean, onSelect: (isPreview: Boolean) -> Unit) {
    val colors = PrimerTheme.colors
    Row(Modifier.fillMaxWidth().background(colors.background.muted).selectableGroup()) {
        Tab("Write", isSelected = !isPreview) { onSelect(false) }
        Tab("Preview", isSelected = isPreview) { onSelect(true) }
        Box(Modifier.weight(1f).height(TAB_HEIGHT).lineBelow())
    }
}

/** The selected tab is open towards the text below it. */
@Composable
private fun Tab(text: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Box(
        Modifier.height(TAB_HEIGHT)
            .then(if (isSelected) Modifier.background(colors.background.default).linesBeside() else Modifier.lineBelow())
            .selectable(isSelected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp),
        Alignment.Center,
    ) {
        Text(text, style = PrimerTheme.typography.button, color = if (isSelected) colors.foreground.default else colors.foreground.muted)
    }
}

@Composable
private fun Modifier.lineBelow(): Modifier {
    val color = PrimerTheme.colors.border.default
    return drawBehind {
        val y = size.height - 0.5.dp.toPx()
        drawLine(color, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
    }
}

@Composable
private fun Modifier.linesBeside(): Modifier {
    val color = PrimerTheme.colors.border.default
    return drawBehind {
        val x = size.width - 0.5.dp.toPx()
        drawLine(color, Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
        drawLine(color, Offset(0f, 0f), Offset(0f, size.height), 1.dp.toPx())
    }
}

/** Shows [text] the way GitHub renders it. */
@Composable
internal fun MarkdownPreview(text: String, repo: RepoId?, modifier: Modifier = Modifier) {
    val github = koinInject<GitHubClient>()
    var attempt by remember { mutableIntStateOf(0) }
    var html by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<GitHubException?>(null) }
    LaunchedEffect(text, repo, attempt) {
        error = null
        if (text.isBlank()) return@LaunchedEffect
        try {
            html = github.renderMarkdown(text, repo?.toString())
        } catch (e: GitHubException) {
            error = e
        }
    }
    Box(modifier.fillMaxWidth()) {
        val failure = error
        val content = html
        when {
            text.isBlank() -> Text("Nothing to preview", color = PrimerTheme.colors.foreground.muted)
            failure != null -> ErrorState(failure, onRetry = { attempt++ })
            content == null -> Spinner(Modifier.align(Alignment.Center))
            else -> GitHubHtml(content, Modifier.fillMaxWidth(), repo)
        }
    }
}

private val TAB_HEIGHT = 44.dp
