package io.github.kuucheen.bettergithub.feature.notifications.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.notifications.Activity
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.SubjectDetails
import io.github.kuucheen.bettergithub.feature.notifications.SubjectType
import io.github.kuucheen.bettergithub.feature.notifications.ThreadState
import io.github.kuucheen.bettergithub.feature.notifications.WorkflowTitle
import kotlinx.coroutines.launch

/** How a [ThreadRow] looks besides its content. [selected] is null while nothing is being selected. */
internal data class ThreadRowStyle(
    val showRepo: Boolean,
    val isSaved: Boolean = false,
    val isOpening: Boolean = false,
    val selected: Boolean? = null,
)

/** One notification: where, what, and what happened last. */
@Composable
internal fun ThreadRow(
    thread: NotificationThread,
    details: SubjectDetails?,
    style: ThreadRowStyle,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PrimerTheme.colors
    Box(modifier.background(colors.background.default)) {
        ActionListItem(
            onClick = onClick,
            onLongClick = onLongClick,
            selected = style.selected == true,
            verticalAlignment = Alignment.Top,
            leading = {
                when {
                    style.selected != null -> Checkbox(style.selected, null)
                    style.isOpening -> Spinner(size = 16.dp)
                    else -> ThreadIcon(thread, details?.state, Modifier.padding(top = 1.dp))
                }
            },
        ) {
            Origin(thread, style)
            Text(
                titleText(thread.subject.title),
                Modifier.padding(top = 2.dp),
                style = PrimerTheme.typography.titleSmall,
                color = if (thread.unread) colors.foreground.default else colors.foreground.muted,
                fontWeight = if (thread.unread) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            details?.activity?.let { LastActivity(it) }
        }
        if (thread.unread && style.selected == null) {
            Box(
                Modifier.padding(start = 4.dp, top = 15.dp).size(8.dp).background(colors.background.accentEmphasis, CircleShape)
                    .semantics { contentDescription = "Unread" },
            )
        }
    }
}

@Composable
private fun Origin(thread: NotificationThread, style: ThreadRowStyle) {
    val caption = PrimerTheme.typography.caption
    val muted = PrimerTheme.colors.foreground.muted
    val number = thread.number?.let { "#$it" }
    val origin = if (style.showRepo) listOfNotNull(thread.repository.fullName, number).joinToString(" ") else number
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Row(Modifier.weight(1f)) {
            if (origin != null) {
                Text(origin, Modifier.weight(1f, fill = false), style = caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
                Text(" · ", style = caption, color = muted)
            }
            Text(thread.reason.title, style = caption, color = muted, maxLines = 1)
        }
        if (style.isSaved) Octicon(Octicons.BookmarkFill16, "Saved", tint = PrimerTheme.colors.foreground.accent, size = 12.dp)
        Text(thread.updatedAt.shortRelativeTime(), style = caption, color = muted, maxLines = 1)
    }
}

@Composable
private fun LastActivity(activity: Activity) {
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp)) {
        Avatar(activity.avatarUrl, null, Modifier.padding(top = 1.dp), size = 16.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(activity.login) }
                append(activity.summary)
            },
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The icon of the subject, in the color of its [state] once that is known. */
@Composable
internal fun ThreadIcon(thread: NotificationThread, state: ThreadState?, modifier: Modifier = Modifier) {
    val fg = PrimerTheme.colors.foreground
    val (icon, tint) = when (state) {
        is ThreadState.IssueOrPull -> state.state.style().let { it.icon to it.foreground }
        ThreadState.Discussion.Open -> Octicons.CommentDiscussion16 to fg.muted
        ThreadState.Discussion.Answered -> Octicons.CommentDiscussion16 to fg.success
        ThreadState.Discussion.Closed -> Octicons.DiscussionClosed16 to fg.done
        ThreadState.Discussion.Outdated -> Octicons.DiscussionOutdated16 to fg.muted
        ThreadState.Discussion.Duplicate -> Octicons.DiscussionDuplicate16 to fg.muted
        null -> thread.stillIcon()
    }
    Octicon(icon, thread.type.title, modifier, tint = tint)
}

@Composable
private fun NotificationThread.stillIcon(): Pair<ImageVector, Color> {
    val fg = PrimerTheme.colors.foreground
    return when (type) {
        SubjectType.Issue -> Octicons.IssueOpened16 to fg.muted
        SubjectType.PullRequest -> Octicons.GitPullRequest16 to fg.muted
        SubjectType.Discussion -> Octicons.CommentDiscussion16 to fg.muted
        SubjectType.Release -> Octicons.Tag16 to fg.muted
        SubjectType.Commit -> Octicons.GitCommit16 to fg.muted
        SubjectType.CheckSuite -> when (WorkflowTitle.parse(subject.title)?.status) {
            "failure" -> Octicons.XCircle16 to fg.danger
            "success" -> Octicons.CheckCircle16 to fg.success
            else -> Octicons.Workflow16 to fg.muted
        }
        SubjectType.WorkflowRun -> Octicons.Rocket16 to fg.attention
        SubjectType.Invitation -> Octicons.Mail16 to fg.muted
        SubjectType.VulnerabilityAlert, SubjectType.DependabotAlerts -> Octicons.Dependabot16 to fg.attention
        SubjectType.Advisory -> Octicons.ShieldLock16 to fg.muted
        SubjectType.Other -> Octicons.Bell16 to fg.muted
    }
}

/** What happens when a row is swiped. */
internal class SwipeAction(val text: String, val icon: ImageVector, val removesRow: Boolean, val run: () -> Unit)

/** Swiping to the right runs [right], swiping to the left runs [left]. */
@Composable
internal fun Swipeable(right: SwipeAction?, left: SwipeAction?, enabled: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Not saved across recreation: a row that comes back through "Undo" has to start in its place.
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold = { it * 0.35f }) }
    val scope = rememberCoroutineScope()
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> right?.let { SwipeBackground(it, PrimerTheme.colors.background.successEmphasis, Alignment.CenterStart) }
                SwipeToDismissBoxValue.EndToStart -> left?.let { SwipeBackground(it, PrimerTheme.colors.background.accentEmphasis, Alignment.CenterEnd) }
                SwipeToDismissBoxValue.Settled -> Unit
            }
        },
        modifier = modifier,
        enableDismissFromStartToEnd = right != null,
        enableDismissFromEndToStart = left != null,
        gesturesEnabled = enabled,
        onDismiss = { value ->
            val action = if (value == SwipeToDismissBoxValue.StartToEnd) right else left
            action?.run?.invoke()
            if (action?.removesRow != true) scope.launch { state.reset() }
        },
    ) { content() }
}

@Composable
private fun SwipeBackground(action: SwipeAction, color: Color, alignment: Alignment) {
    val foreground = PrimerTheme.colors.foreground.onEmphasis
    Box(Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp), alignment) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(action.icon, null, tint = foreground, size = 20.dp)
            Text(action.text, style = PrimerTheme.typography.button, color = foreground)
        }
    }
}
