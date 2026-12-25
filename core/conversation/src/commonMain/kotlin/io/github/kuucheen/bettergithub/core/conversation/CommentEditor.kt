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
    val base = remember(comment.id) { EditBase(comment, drafts) }
    val mayBeEmpty = comment.kind == CommentKind.Issue || comment.kind == CommentKind.PullRequest
    Column(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(12.dp)) {
        MarkdownEditor(
            state.text,
            { text ->
                base.keep()
                state.changeText(text)
            },
            repo = conversation.repo,
            mentions = conversation.mentions,
            enabled = !state.isSending,
        )
        state.error?.let { Banner(it, variant = BannerVariant.Critical) }
        Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
            Button("Cancel", enabled = !state.isSending, onClick = {
                state.discard()
                base.forget()
                onClose()
            })
            Button(
                text = "Update comment",
                variant = ButtonVariant.Primary,
                enabled = state.text != comment.body && (mayBeEmpty || !state.isBlank),
                loading = state.isSending,
                onClick = {
                    state.send { text ->
                        controller.edit(comment, text, base.text, onConflict = base::replace)
                        base.forget()
                        onClose()
                    }
                },
            )
        }
    }
}

/**
 * The text a comment had when the user began to change it. It is stored next to the draft, which may be sent much later,
 * to notice when somebody else has changed the comment in between.
 */
private class EditBase(comment: CommentUi, private val drafts: DraftStore) {
    private val key = "edit-base:${comment.id}"

    var text = if (drafts.get("edit:${comment.id}").isEmpty()) comment.body else drafts.get(key).ifEmpty { comment.body }
        private set

    fun keep() {
        if (drafts.get(key) != text) drafts.set(key, text)
    }

    fun replace(current: String) {
        text = current
        drafts.set(key, current)
    }

    fun forget() = drafts.clear(key)
}
