package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

/** Offers people, issues or emoji between the text and the toolbar, where the keyboard can't cover them. */
@Composable
internal fun SuggestionList(state: EditorState, repo: RepoId?, mentions: List<String>) {
    val github = koinInject<GitHubClient>()
    val source = remember(github, repo, mentions) { SuggestionSource(github, repo, mentions) }
    val query = state.content.suggestionQuery()?.takeUnless { it.kind == SuggestionKind.Issues && repo == null }
    var suggestions by remember { mutableStateOf(emptyList<Suggestion>()) }
    LaunchedEffect(source, query) {
        if (query == null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val immediate = source.immediate(query)
        // Older suggestions stay while typing goes on, so that the list doesn't flicker.
        if (immediate.isNotEmpty() || suggestions.firstOrNull()?.kind != query.kind) suggestions = immediate
        delay(TYPING_PAUSE_MILLIS)
        try {
            suggestions = source.find(query)
        } catch (_: GitHubException) {
            // Suggestions are only a help; the text can be written without them.
            suggestions = immediate
        }
    }
    if (query == null || suggestions.isEmpty()) return
    Divider()
    Column(Modifier.fillMaxWidth().heightIn(max = MAX_HEIGHT).verticalScroll(rememberScrollState())) {
        suggestions.forEach { suggestion ->
            SuggestionRow(suggestion) { state.edit { suggestionQuery()?.let { accept(it, suggestion.insert) } ?: this } }
        }
    }
}

private val Suggestion.kind: SuggestionKind
    get() = when (this) {
        is Suggestion.Person -> SuggestionKind.People
        is Suggestion.Issue -> SuggestionKind.Issues
        is Suggestion.Symbol -> SuggestionKind.Emoji
    }

@Composable
private fun SuggestionRow(suggestion: Suggestion, onClick: () -> Unit) {
    Row(
        // The text has to keep the focus, or the list would disappear before the tap counts.
        Modifier.fillMaxWidth().focusProperties { canFocus = false }.clickable(onClick = onClick)
            .heightIn(min = 44.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp), Alignment.Center) { SuggestionIcon(suggestion) }
        when (suggestion) {
            is Suggestion.Person -> TitleAndDetail(suggestion.login, suggestion.name.orEmpty())
            is Suggestion.Issue -> {
                Text(
                    suggestion.title,
                    Modifier.weight(1f, fill = false),
                    style = PrimerTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(suggestion.insert, style = PrimerTheme.typography.bodyMedium, color = PrimerTheme.colors.foreground.muted)
            }
            is Suggestion.Symbol -> TitleAndDetail(suggestion.emoji.name, "")
        }
    }
}

@Composable
private fun SuggestionIcon(suggestion: Suggestion) = when (suggestion) {
    is Suggestion.Person -> if (suggestion.avatarUrl != null) {
        Avatar(suggestion.avatarUrl, null)
    } else {
        Octicon(Octicons.Mention16, null, tint = PrimerTheme.colors.foreground.muted)
    }
    is Suggestion.Issue -> StateIcon(suggestion.state)
    is Suggestion.Symbol -> suggestion.emoji.characters.let { characters ->
        if (characters != null) Text(characters) else AsyncImage(suggestion.emoji.imageUrl, null, Modifier.size(20.dp))
    }
}

@Composable
private fun TitleAndDetail(title: String, detail: String) {
    Text(title, style = PrimerTheme.typography.titleSmall, maxLines = 1)
    Text(
        detail,
        style = PrimerTheme.typography.bodyMedium,
        color = PrimerTheme.colors.foreground.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private const val TYPING_PAUSE_MILLIS = 250L
private val MAX_HEIGHT = 200.dp
