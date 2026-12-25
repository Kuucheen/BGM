package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.conversation.CommentCard
import io.github.kuucheen.bettergithub.core.conversation.Conversation
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.IconText
import kotlinx.coroutines.delay

/** What can be done with a comment and its replies, apart from what every comment has. */
internal class ThreadActions(
    val onUpvote: (ReplyUi) -> Unit,
    val onSetAnswer: (ReplyUi, Boolean) -> Unit,
    /** Null when the viewer can't write. */
    val onReply: ((ThreadUi) -> Unit)?,
    val onLoadEarlier: (ThreadUi) -> Unit,
)

/** A comment with its replies inside the same frame, like on github.com. The comment [target] is highlighted. */
@Composable
internal fun ThreadCard(
    thread: ThreadUi,
    conversation: Conversation,
    actions: ThreadActions,
    target: CommentTarget?,
    isLoadingEarlier: Boolean,
    modifier: Modifier = Modifier,
) {
    val top = thread.top
    val colors = PrimerTheme.colors
    val replies = @Composable { Replies(thread, conversation, actions, target, isLoadingEarlier) }
    if (top.isDeleted) {
        BorderBox(modifier) {
            IconText("This comment was deleted.", Octicons.Trash16, Modifier.padding(16.dp))
            replies()
        }
        return
    }
    val frame = when {
        top.isTarget(target) -> Modifier.border(2.dp, colors.border.attentionEmphasis, PrimerShape)
        top.isAnswer -> Modifier.border(2.dp, colors.border.successEmphasis, PrimerShape)
        else -> Modifier
    }
    CommentCard(
        comment = top.comment,
        conversation = conversation,
        modifier = modifier.then(frame),
        menuItems = answerItems(top, actions),
        labels = answerLabel(top),
        footer = {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                UpvoteButton(top.upvotes, { actions.onUpvote(top) })
                if (top.canMarkAsAnswer) {
                    val mark = { actions.onSetAnswer(top, true) }
                    Button("Mark as answer", mark, leadingIcon = Octicons.Check16, variant = ButtonVariant.Invisible)
                } else if (thread.replyCount > 0) {
                    Text(
                        plural(thread.replyCount, "reply", "replies"),
                        Modifier.weight(1f),
                        style = PrimerTheme.typography.caption,
                        color = colors.foreground.muted,
                    )
                }
            }
            replies()
        },
    )
}

@Composable
private fun Replies(
    thread: ThreadUi,
    conversation: Conversation,
    actions: ThreadActions,
    target: CommentTarget?,
    isLoadingEarlier: Boolean,
) {
    val colors = PrimerTheme.colors
    Column(Modifier.fillMaxWidth().background(colors.background.muted)) {
        if (thread.hidden > 0) {
            Divider()
            Button(
                "Show ${plural(thread.hidden, "previous reply", "previous replies")}",
                { actions.onLoadEarlier(thread) },
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                variant = ButtonVariant.Invisible,
                leadingIcon = Octicons.Unfold16,
                loading = isLoadingEarlier,
            )
        }
        thread.replies.forEach { reply ->
            Divider()
            Reply(reply, conversation, actions, target)
        }
        if (actions.onReply != null) {
            Divider()
            Button(
                "Write a reply",
                { actions.onReply.invoke(thread) },
                Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                variant = ButtonVariant.Invisible,
                leadingIcon = Octicons.Reply16,
            )
        }
    }
}

@Composable
private fun Reply(reply: ReplyUi, conversation: Conversation, actions: ThreadActions, target: CommentTarget?) {
    val colors = PrimerTheme.colors
    val position = remember { BringIntoViewRequester() }
    val isTarget = reply.isTarget(target)
    LaunchedEffect(target) {
        if (!isTarget || target == null || target.isReplyReached) return@LaunchedEffect
        position.bringIntoView()
        // The comments above still grow while their text and images are prepared.
        delay(TIME_TO_GROW)
        position.bringIntoView()
        target.isReplyReached = true
    }
    val background = when {
        isTarget -> Modifier.background(colors.background.attentionMuted)
        reply.isAnswer -> Modifier.background(colors.background.successMuted)
        else -> Modifier
    }
    CommentCard(
        comment = reply.comment,
        conversation = conversation,
        modifier = Modifier.bringIntoViewRequester(position).then(background).padding(horizontal = 12.dp),
        bordered = false,
        menuItems = answerItems(reply, actions),
        labels = answerLabel(reply),
    )
}

private const val TIME_TO_GROW = 700L

private fun ReplyUi.isTarget(target: CommentTarget?): Boolean = target != null && comment.databaseId == target.databaseId

private fun answerItems(reply: ReplyUi, actions: ThreadActions): List<MenuItem> = listOfNotNull(
    MenuItem("Mark as answer", Octicons.Check16) { actions.onSetAnswer(reply, true) }.takeIf { reply.canMarkAsAnswer },
    MenuItem("Unmark as answer", Octicons.X16) { actions.onSetAnswer(reply, false) }.takeIf { reply.canUnmarkAsAnswer },
)

private fun answerLabel(reply: ReplyUi): (@Composable () -> Unit)? =
    if (reply.isAnswer) ({ Label("Answer", variant = LabelVariant.Success) }) else null

/** The answer below the question, so that nobody has to look for it. */
@Composable
internal fun AnswerCard(answer: ReplyUi, conversation: Conversation, onShow: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Column(modifier.clip(PrimerShape).background(colors.background.default).border(1.dp, colors.border.successEmphasis, PrimerShape)) {
        Row(
            Modifier.fillMaxWidth().background(colors.background.successMuted).padding(start = 12.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            val text = "Answered by ${answer.comment.author.displayName}"
            IconText(text, Octicons.CheckCircleFill16, Modifier.weight(1f), colors.foreground.success)
            Button("Go to answer", onShow, variant = ButtonVariant.Invisible, trailingIcon = Octicons.ArrowDown16)
        }
        CommentCard(answer.comment, conversation, Modifier.padding(horizontal = 12.dp), bordered = false)
    }
}
