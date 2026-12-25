package io.github.kuucheen.bettergithub.feature.pulls.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.network.graphql.type.Comment
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewEvent

/** The three ways to end a review, with the words of github.com. */
enum class ReviewVerdict(val event: PullRequestReviewEvent, val title: String, val description: String) {
    Comment(PullRequestReviewEvent.COMMENT, "Comment", "Submit general feedback without explicit approval."),
    Approve(PullRequestReviewEvent.APPROVE, "Approve", "Submit feedback and approve merging these changes."),
    RequestChanges(PullRequestReviewEvent.REQUEST_CHANGES, "Request changes", "Submit feedback suggesting changes."),
}

/** GitHub wants an explanation, except for approvals and when there are comments on lines already. */
fun ReviewVerdict.canSubmit(body: String, pendingComments: Int): Boolean =
    this == ReviewVerdict.Approve || body.isNotBlank() || (pendingComments > 0 && this == ReviewVerdict.Comment)

/** Submits the review. [isAuthor] is true for people looking at their own pull request, who can only comment. */
@Composable
fun FinishReviewSheet(threads: PullThreads, context: ThreadContext, isAuthor: Boolean, onDismiss: () -> Unit) {
    val model = context.model
    val summary = model.summary
    var verdict by rememberSaveable { mutableStateOf(ReviewVerdict.Comment) }
    var discarding by remember { mutableStateOf(false) }
    val pending = threads.pendingComments
    BottomSheet(onDismiss, title = "Finish your review") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            MarkdownEditor(
                text = summary.text,
                onTextChange = summary::changeText,
                repo = context.repo,
                mentions = context.conversation.mentions,
                minLines = 4,
                enabled = !summary.isSending,
            )
            Column {
                ReviewVerdict.entries.forEach { option ->
                    VerdictRow(option, option == verdict, enabled = option == ReviewVerdict.Comment || !isAuthor) { verdict = option }
                }
            }
            if (isAuthor) {
                Text(
                    "Pull request authors can't approve or request changes on their own pull request.",
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            summary.error?.let { Banner(it, variant = BannerVariant.Critical, title = "Your review wasn't submitted") }
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End), Arrangement.spacedBy(8.dp)) {
                if (threads.pendingReviewId != null) {
                    Button("Discard review", { discarding = true }, variant = ButtonVariant.Danger, enabled = !summary.isSending)
                }
                Button(
                    text = "Submit review",
                    onClick = {
                        summary.send { text ->
                            model.submit(context.head.sha, verdict.event, text)
                            onDismiss()
                        }
                    },
                    variant = ButtonVariant.Primary,
                    count = pending.takeIf { it > 0 },
                    enabled = verdict.canSubmit(summary.text, pending),
                    loading = summary.isSending,
                )
            }
        }
    }
    if (discarding) {
        ConfirmDialog(
            title = "Discard review",
            text = "This deletes your ${plural(pending, "pending comment")}. It can't be undone.",
            confirmText = "Discard review",
            onConfirm = {
                threads.pendingReviewId?.let(model::discard)
                onDismiss()
            },
            onDismiss = { discarding = false },
            danger = true,
        )
    }
}

@Composable
private fun VerdictRow(verdict: ReviewVerdict, isSelected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    Row(
        Modifier.fillMaxWidth().selectable(
            isSelected,
            enabled,
            Role.RadioButton,
            onClick = onSelect,
        ).heightIn(min = 44.dp).padding(vertical = 6.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(isSelected, onClick = null, enabled = enabled)
        Column {
            Text(verdict.title, style = PrimerTheme.typography.titleSmall, color = if (enabled) colors.default else colors.disabled)
            Text(verdict.description, style = PrimerTheme.typography.caption, color = if (enabled) colors.muted else colors.disabled)
        }
    }
}

/** Reminds of comments nobody else can see yet. */
@Composable
fun PendingReviewBar(count: Int, onFinish: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Column(modifier.background(colors.background.attentionMuted)) {
        Divider(color = colors.border.attentionMuted)
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(if (count == 0) "You started a review" else plural(count, "pending comment"), Modifier.weight(1f))
            Button("Finish your review", onFinish, variant = ButtonVariant.Primary)
        }
    }
}
