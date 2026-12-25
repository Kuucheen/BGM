package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.rememberComposerState
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor

/**
 * Writes a comment on lines or on a whole file. [suggestedLines] is the code a suggested change starts with.
 * [onCommentOnFile] switches from the lines to the whole file.
 */
@Composable
fun CommentSheet(
    target: CommentTarget,
    suggestedLines: String?,
    context: ThreadContext,
    onDismiss: () -> Unit,
    onCommentOnFile: () -> Unit,
) {
    val state = rememberComposerState("comment:${context.repo}#${target.path}:${target.range?.describe()}")
    val name = target.path.substringAfterLast('/')
    val send = { action: String, startReview: Boolean ->
        state.send(action) { text ->
            context.model.comment(context.head.sha, target, text, startReview)
            onDismiss()
        }
    }
    BottomSheet(onDismiss, title = if (target.range == null) "Comment on $name" else "Comment on ${target.range.describe()}") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            if (target.range != null) LinkText("Comment on the whole file instead", onCommentOnFile)
            MarkdownEditor(
                text = state.text,
                onTextChange = state::changeText,
                repo = context.repo,
                mentions = context.conversation.mentions,
                minLines = 5,
                enabled = !state.isSending,
                suggestedLines = suggestedLines,
            )
            state.error?.let { Banner(it, variant = BannerVariant.Critical, title = "Your comment wasn't sent") }
            ReviewCommentButtons(state, context.hasPendingReview, singleText = "Add single comment", send = send, onCancel = onDismiss)
        }
    }
}
