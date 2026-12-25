package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.conversation.CommentComposer
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionCloseReason
import io.github.kuucheen.bettergithub.core.ui.IconText

private const val STATE = "state"

/** The comment box, which is also used for replies so that it always stays in the same place above the keyboard. */
@Composable
internal fun DiscussionComposer(discussion: DiscussionDetails, mentions: List<String>, model: DiscussionModel) {
    val replyingTo by model.replyingTo.collectAsStateWithLifecycle()
    val thread = replyingTo
    if (thread != null && discussion.lockedText == null) {
        ReplyComposer(discussion, thread, mentions, model)
        return
    }
    CommentComposer(
        state = model.composer,
        onSend = model::comment,
        repo = discussion.repo,
        mentions = mentions,
        lockedText = discussion.lockedText,
    ) { composer ->
        if (discussion.permissions.canClose) {
            ActionMenu(closeMenu { reason -> composer.send(STATE) { model.close(it, reason) } }) { open ->
                Button(
                    text = if (composer.isBlank) "Close discussion" else "Close with comment",
                    onClick = open,
                    leadingIcon = Octicons.DiscussionClosed16,
                    trailingIcon = Octicons.TriangleDown16,
                    enabled = !composer.isSending,
                    loading = composer.sendingAction == STATE,
                )
            }
        } else if (discussion.permissions.canReopen) {
            Button(
                text = if (composer.isBlank) "Reopen discussion" else "Reopen with comment",
                onClick = { composer.send(STATE) { model.reopen(it) } },
                leadingIcon = Octicons.CommentDiscussion16,
                enabled = !composer.isSending,
                loading = composer.sendingAction == STATE,
            )
        }
    }
}

@Composable
private fun ReplyComposer(discussion: DiscussionDetails, thread: ThreadUi, mentions: List<String>, model: DiscussionModel) {
    val state = model.replyComposer(thread.id)
    // The box closes after sending or when the user leaves it. The draft stays with the comment.
    LaunchedEffect(state.isExpanded) { if (!state.isExpanded) model.cancelReply() }
    Column {
        Divider(color = PrimerTheme.colors.border.default)
        Row(
            Modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconText("Replying to ${thread.top.comment.author.displayName}", Octicons.Reply16, Modifier.weight(1f))
            IconButton(Octicons.X16, "Cancel reply", model::cancelReply)
        }
        CommentComposer(
            state = state,
            onSend = { model.reply(thread.id, it) },
            repo = discussion.repo,
            mentions = (listOf(thread.top.comment.author.login) + mentions).distinct(),
            placeholder = "Write a reply",
            sendText = "Reply",
        )
    }
}

/** The three ways of closing a discussion, with the explanations of github.com. */
internal fun closeMenu(onClose: (DiscussionCloseReason) -> Unit): List<MenuItem> = listOf(
    MenuItem("Close as resolved", Octicons.DiscussionClosed16, "The discussion has been resolved") {
        onClose(DiscussionCloseReason.RESOLVED)
    },
    MenuItem("Close as outdated", Octicons.DiscussionOutdated16, "The discussion is no longer relevant") {
        onClose(DiscussionCloseReason.OUTDATED)
    },
    MenuItem("Close as duplicate", Octicons.DiscussionDuplicate16, "The discussion is a duplicate of another") {
        onClose(DiscussionCloseReason.DUPLICATE)
    },
)
