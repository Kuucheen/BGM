package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/**
 * The bar at the bottom of a conversation that opens into GitHub's comment box. Put it below the list of comments; it keeps
 * clear of the keyboard and the navigation bar itself.
 *
 * [onSend] throws a `GitHubException` when it fails; the text is kept then, see [ComposerState].
 * [extraButtons] stand next to the send button, for example to close the issue:
 *
 * ```
 * CommentComposer(state, onSend = { model.comment(it) }) { composer ->
 *     Button(
 *         if (composer.isBlank) "Close issue" else "Close with comment",
 *         onClick = { composer.send("close") { model.close(comment = it.ifBlank { null }) } },
 *         loading = composer.sendingAction == "close",
 *         enabled = !composer.isSending,
 *     )
 * }
 * ```
 *
 * With [lockedText] nobody can write and the bar explains why, for example "This conversation is locked to collaborators."
 */
@Composable
fun CommentComposer(
    state: ComposerState,
    onSend: suspend (text: String) -> Unit,
    modifier: Modifier = Modifier,
    repo: RepoId? = null,
    mentions: List<String> = emptyList(),
    placeholder: String = "Leave a comment",
    sendText: String = "Comment",
    lockedText: String? = null,
    extraButtons: @Composable RowScope.(ComposerState) -> Unit = {},
) {
    val colors = PrimerTheme.colors
    Column(
        modifier.fillMaxWidth().background(colors.background.default).windowInsetsPadding(
            WindowInsets.ime.union(WindowInsets.navigationBars),
        ),
    ) {
        Divider(color = colors.border.default)
        when {
            lockedText != null -> LockedBar(lockedText)
            state.isExpanded -> OpenComposer(state, onSend, repo, mentions, placeholder, sendText, extraButtons)
            else -> ClosedComposer(state, placeholder)
        }
    }
}

@Composable
private fun LockedBar(text: String) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Octicon(Octicons.Lock16, null, tint = muted)
        Text(text, style = PrimerTheme.typography.bodySmall, color = muted)
    }
}

@Composable
private fun ClosedComposer(state: ComposerState, placeholder: String) {
    val colors = PrimerTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(PrimerShape)
            .background(colors.background.muted)
            .border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClickLabel = placeholder, onClick = state::expand)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (state.isBlank) placeholder else state.text.trim().lineSequence().first(),
            style = PrimerTheme.typography.bodyMedium,
            color = if (state.isBlank) colors.foreground.muted else colors.foreground.default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!state.isBlank) Label("Draft", variant = LabelVariant.Attention)
    }
}

@Composable
private fun OpenComposer(
    state: ComposerState,
    onSend: suspend (String) -> Unit,
    repo: RepoId?,
    mentions: List<String>,
    placeholder: String,
    sendText: String,
    extraButtons: @Composable RowScope.(ComposerState) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = state::collapse)
    Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Add a comment", Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
            IconButton(Octicons.ChevronDown16, "Close editor", state::collapse)
        }
        // On small screens the editor gets what the keyboard and the buttons leave over.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            MarkdownEditor(
                text = state.text,
                onTextChange = state::changeText,
                modifier = Modifier.focusRequester(focus),
                placeholder = placeholder,
                repo = repo,
                mentions = mentions,
                minLines = 4,
                enabled = !state.isSending,
            )
        }
        state.error?.let { error ->
            val title = if (state.isBlank) null else "Your comment wasn't sent"
            Banner(error, Modifier.padding(top = 8.dp), BannerVariant.Critical, title)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp, Alignment.End), Alignment.CenterVertically) {
            extraButtons(state)
            Button(
                text = sendText,
                onClick = { state.send(block = onSend) },
                variant = ButtonVariant.Primary,
                enabled = !state.isBlank && !state.isSending,
                loading = state.sendingAction == ComposerState.SEND,
            )
        }
    }
}
