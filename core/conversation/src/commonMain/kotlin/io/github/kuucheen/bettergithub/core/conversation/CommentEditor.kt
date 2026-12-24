package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import org.koin.compose.koinInject

/** Replaces the text of a comment while it is being edited. */
@Composable
internal fun CommentEditor(comment: CommentUi, conversation: Conversation, controller: CommentController, onClose: () -> Unit) {
    val drafts = koinInject<DraftStore>()
    // Saving continues in the scope of the view model when the card is scrolled away.
    val state = remember(comment.id) { ComposerState("edit:${comment.id}", drafts, controller.scope, initialText = comment.body) }
    val mayBeEmpty = comment.kind == CommentKind.Issue || comment.kind == CommentKind.PullRequest
    Column(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp)) {
        MarkdownEditor(
            state.text,
            state::changeText,
            repo = conversation.repo,
            mentions = conversation.mentions,
            enabled = !state.isSending,
        )
        state.error?.let { Banner(it, variant = BannerVariant.Critical) }
        Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
            Button("Cancel", enabled = !state.isSending, onClick = {
                state.discard()
                onClose()
            })
            Button(
                text = "Update comment",
                variant = ButtonVariant.Primary,
                enabled = state.text != comment.body && (mayBeEmpty || !state.isBlank),
                loading = state.isSending,
                onClick = {
                    state.send { text ->
                        controller.edit(comment, text)
                        onClose()
                    }
                },
            )
        }
    }
}
