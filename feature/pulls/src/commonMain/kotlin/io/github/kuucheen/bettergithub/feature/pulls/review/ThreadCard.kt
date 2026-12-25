package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.conversation.CommentCard
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.ComposerState
import io.github.kuucheen.bettergithub.core.conversation.Conversation
import io.github.kuucheen.bettergithub.core.conversation.rememberComposerState
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** What a [ThreadCard] needs to know about its pull request. */
@Immutable
data class ThreadContext(
    val repo: RepoId,
    val model: ReviewModel,
    val conversation: Conversation,
    val head: PullHead,
    val hasPendingReview: Boolean,
    /** Whether the user may push to the branch and therefore commit suggested changes. */
    val canCommitSuggestions: Boolean,
)

/**
 * A review thread with its comments, a box for replies and the button that resolves it. Resolved threads start folded.
 * With [showExcerpt] the header names the file and the lines of code are shown, as needed outside of the diff.
 */
@Composable
fun ThreadCard(
    thread: ReviewThread,
    context: ThreadContext,
    modifier: Modifier = Modifier,
    showExcerpt: Boolean = false,
    onOpenDiff: (() -> Unit)? = null,
) {
    var expanded by rememberSaveable(thread.id, thread.isResolved) { mutableStateOf(!thread.isResolved) }
    BorderBox(modifier) {
        ThreadHeader(thread, showExcerpt, expanded, onToggle = { expanded = !expanded })
        if (!expanded) return@BorderBox
        Divider()
        if (showExcerpt && thread.diffHunk.isNotEmpty() && !thread.isOnFile) {
            DiffExcerpt(
                thread,
                if (onOpenDiff != null) Modifier.clickable(onClickLabel = "Show in diff", onClick = onOpenDiff) else Modifier,
            )
            Divider()
        }
        thread.comments.forEach { entry ->
            CommentCard(
                comment = entry.comment,
                conversation = context.conversation,
                modifier = Modifier.padding(horizontal = 12.dp),
                bordered = false,
                labels = if (entry.isPending) { { Label("Pending", variant = LabelVariant.Attention) } } else null,
                footer = { SuggestionButtons(thread, entry.comment, context) },
            )
        }
        Divider()
        ThreadFooter(thread, context)
    }
}

@Composable
private fun ThreadHeader(thread: ReviewThread, showPath: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val colors = PrimerTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background.muted)
            .clickable(onClickLabel = if (expanded) "Hide conversation" else "Show conversation", onClick = onToggle)
            .heightIn(min = 44.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            if (showPath) {
                Text(
                    thread.path,
                    style = PrimerTheme.typography.codeInline,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(thread.subtitle(expanded), style = PrimerTheme.typography.caption, color = colors.foreground.muted)
                if (thread.isOutdated) Label("Outdated", variant = LabelVariant.Attention)
                if (thread.isResolved) Label("Resolved", variant = LabelVariant.Done)
            }
        }
        Octicon(if (expanded) Octicons.Fold16 else Octicons.Unfold16, null, tint = colors.foreground.muted)
    }
}

private fun ReviewThread.subtitle(expanded: Boolean): String {
    val place = if (isOnFile) "Comment on this file" else "Comment on ${(range ?: originalRange)!!.describe()}"
    val people = comments.map { it.comment.author.displayName }.distinct()
    return when {
        isResolved && resolvedBy != null -> "$resolvedBy marked this as resolved"
        expanded -> place
        else -> "${plural(comments.size, "comment")} by ${people.joinToString(", ")}"
    }
}

/** Offers to commit the changes a comment suggests, as long as the lines still look like they did then. */
@Composable
private fun SuggestionButtons(thread: ReviewThread, comment: CommentUi, context: ThreadContext) {
    val suggestions = remember(comment.body) { suggestionsIn(comment.body) }
    val range = thread.range
    if (suggestions.isEmpty() || !context.canCommitSuggestions || thread.isResolved || range == null || range.side != DiffSide.Right) return
    val running by context.model.running.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf<String?>(null) }
    FlowRow(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        suggestions.forEachIndexed { index, suggestion ->
            Button(
                text = if (suggestions.size == 1) "Commit suggestion" else "Commit suggestion ${index + 1}",
                onClick = { confirming = suggestion },
                size = ButtonSize.Small,
                loading = "suggestion:${comment.id}" in running,
            )
        }
    }
    confirming?.let { suggestion ->
        ConfirmDialog(
            title = "Commit suggestion",
            text = "This changes ${thread.path} with a new commit on the branch ${context.head.branch}.",
            confirmText = "Commit changes",
            onConfirm = { context.model.commitSuggestion(context.head, thread, comment, suggestion) },
            onDismiss = { confirming = null },
        )
    }
}

@Composable
private fun ThreadFooter(thread: ReviewThread, context: ThreadContext) {
    val reply = rememberComposerState("thread:${thread.id}")
    val model = context.model
    if (reply.isExpanded) {
        ReplyEditor(reply, thread, context)
        return
    }
    FlowRow(Modifier.fillMaxWidth().padding(12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        if (thread.canReply) Button(if (reply.isBlank) "Reply…" else "Continue your reply…", reply::expand, leadingIcon = Octicons.Reply16)
        if (thread.canResolve && !thread.isResolved) Button("Resolve conversation", { model.setResolved(thread, true) })
        if (thread.canUnresolve && thread.isResolved) Button("Unresolve conversation", { model.setResolved(thread, false) })
    }
}

@Composable
private fun ReplyEditor(reply: ComposerState, thread: ReviewThread, context: ThreadContext) {
    val send = { action: String, startReview: Boolean ->
        reply.send(action) { text -> context.model.reply(context.head.sha, thread, text, startReview) }
    }
    Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
        MarkdownEditor(
            text = reply.text,
            onTextChange = reply::changeText,
            placeholder = "Leave a reply",
            repo = context.repo,
            mentions = context.conversation.mentions,
            minLines = 3,
            enabled = !reply.isSending,
        )
        reply.error?.let { Banner(it, variant = BannerVariant.Critical) }
        ReviewCommentButtons(reply, context.hasPendingReview, singleText = "Reply", send = send, onCancel = reply::collapse)
    }
}

/** The choice between publishing at once and collecting comments for a review. While one is pending there is no choice. */
@Composable
internal fun ReviewCommentButtons(
    state: ComposerState,
    hasPendingReview: Boolean,
    singleText: String,
    send: (action: String, startReview: Boolean) -> Unit,
    onCancel: () -> Unit,
) {
    val enabled = !state.isBlank && !state.isSending
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Arrangement.spacedBy(8.dp)) {
        Button("Cancel", onCancel, enabled = !state.isSending)
        if (hasPendingReview) {
            Button(
                "Add review comment",
                { send(ComposerState.SEND, false) },
                variant = ButtonVariant.Primary,
                enabled = enabled,
                loading = state.sendingAction == ComposerState.SEND,
            )
        } else {
            Button(singleText, { send(ComposerState.SEND, false) }, enabled = enabled, loading = state.sendingAction == ComposerState.SEND)
            Button(
                "Start a review",
                { send(START_REVIEW, true) },
                variant = ButtonVariant.Primary,
                enabled = enabled,
                loading = state.sendingAction == START_REVIEW,
            )
        }
    }
}

private const val START_REVIEW = "start-review"
