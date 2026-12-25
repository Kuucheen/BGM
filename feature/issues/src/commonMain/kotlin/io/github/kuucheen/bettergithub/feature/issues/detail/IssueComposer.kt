package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.CommentComposer
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason

private const val STATE = "state"

/** The comment box with the button that closes or reopens the issue. */
@Composable
internal fun IssueComposer(issue: IssueDetails, model: IssueModel) {
    var pickingDuplicate by remember { mutableStateOf(false) }
    CommentComposer(
        state = model.composer,
        onSend = model::comment,
        repo = issue.subject.repo,
        mentions = issue.metadata.participants.map { it.login },
        lockedText = issue.lockedText,
    ) { composer ->
        val close = { reason: IssueClosedStateReason -> composer.send(STATE) { model.close(it, reason) } }
        if (issue.permissions.canClose) {
            ActionMenu(closeMenu(close, onDuplicate = { pickingDuplicate = true })) { open ->
                Button(
                    text = if (composer.isBlank) "Close issue" else "Close with comment",
                    onClick = open,
                    leadingIcon = Octicons.IssueClosed16,
                    trailingIcon = Octicons.TriangleDown16,
                    enabled = !composer.isSending,
                    loading = composer.sendingAction == STATE,
                )
            }
        } else if (issue.permissions.canReopen) {
            Button(
                text = if (composer.isBlank) "Reopen issue" else "Reopen with comment",
                onClick = { composer.send(STATE) { model.reopen(it) } },
                leadingIcon = Octicons.IssueReopened16,
                enabled = !composer.isSending,
                loading = composer.sendingAction == STATE,
            )
        }
    }
    if (pickingDuplicate) {
        IssuePicker("Duplicate of", issue.subject, onDismiss = { pickingDuplicate = false }) { original ->
            model.composer.send(STATE) { model.close(it, IssueClosedStateReason.DUPLICATE, original.subject) }
        }
    }
}

/** The three ways of closing an issue, with the explanations of github.com. */
internal fun closeMenu(onClose: (IssueClosedStateReason) -> Unit, onDuplicate: () -> Unit): List<MenuItem> = listOf(
    MenuItem("Close as completed", Octicons.IssueClosed16, "Done, closed, fixed, resolved") { onClose(IssueClosedStateReason.COMPLETED) },
    MenuItem("Close as not planned", Octicons.Skip16, "Won't fix, can't repro, stale") { onClose(IssueClosedStateReason.NOT_PLANNED) },
    MenuItem("Close as duplicate", Octicons.Duplicate16, "Duplicate of another issue", onClick = onDuplicate),
)
