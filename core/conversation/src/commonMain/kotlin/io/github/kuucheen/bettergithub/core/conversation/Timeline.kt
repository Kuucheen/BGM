package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TimelineItem

/** Space between the edge of the screen and cards. Use it for whatever else is in the same list. */
val TIMELINE_PADDING = 12.dp

/** Where the text of events starts, for aligning things below it. */
internal val EVENT_INDENT = 44.dp

/**
 * Shows the timeline of an issue or pull request inside a `LazyColumn`. Combine related entries with [grouped] before.
 *
 * [reviewContent] is drawn below a review, usually its threads. [custom] draws entries of the type [TimelineEntry.Custom].
 *
 * ```
 * LazyColumn {
 *     item { TimelineCard { CommentCard(issue.body, conversation) } }
 *     timeline(entries, conversation)
 * }
 * ```
 */
fun LazyListScope.timeline(
    entries: List<TimelineEntry>,
    conversation: Conversation,
    reviewContent: @Composable ColumnScope.(TimelineEntry.Review) -> Unit = {},
    custom: @Composable ColumnScope.(TimelineEntry.Custom) -> Unit = {},
) = items(entries, key = { it.id }, contentType = { it::class }) {
    TimelineRow(it, conversation, reviewContent = reviewContent, custom = custom)
}

/** A single entry, for lists that are not made with [timeline]. */
@Composable
fun TimelineRow(
    entry: TimelineEntry,
    conversation: Conversation,
    modifier: Modifier = Modifier,
    reviewContent: @Composable ColumnScope.(TimelineEntry.Review) -> Unit = {},
    custom: @Composable ColumnScope.(TimelineEntry.Custom) -> Unit = {},
) {
    when (entry) {
        is TimelineEntry.Comment -> TimelineCard(modifier) { CommentCard(entry.comment, conversation) }
        is TimelineEntry.Review -> OnTimeline(modifier) {
            ReviewRow(entry, conversation)
            reviewContent(entry)
        }
        is TimelineEntry.Commits -> OnTimeline(modifier) { CommitsRow(entry) }
        is TimelineEntry.CommitThread -> OnTimeline(modifier) { CommitThreadRow(entry, conversation) }
        is TimelineEntry.Event -> OnTimeline(modifier) { EventRow(entry, conversation) }
        is TimelineEntry.NewChanges -> NewChangesRow(modifier)
        is TimelineEntry.Custom -> OnTimeline(modifier) { custom(entry) }
    }
}

/** Puts a card, such as the text of the issue, on the vertical line of the timeline. */
@Composable
fun TimelineCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = OnTimeline(modifier) {
    Column(Modifier.padding(vertical = 8.dp), content = content)
}

/** Draws the vertical line behind the content. */
@Composable
private fun OnTimeline(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    val line = PrimerTheme.colors.border.muted
    Column(
        modifier.fillMaxWidth()
            .drawBehind { drawRect(line, Offset((TIMELINE_PADDING + 15.dp).toPx(), 0f), Size(2.dp.toPx(), size.height)) }
            .padding(horizontal = TIMELINE_PADDING),
        content = content,
    )
}

@Composable
private fun EventRow(entry: TimelineEntry.Event, conversation: Conversation) {
    val change = entry.change
    val tone = (change as? TimelineChange.Other)?.tone ?: EventTone.Default
    TimelineBadgeRow(change.icon, tone) { EventLine(entry.actor, entry.sentence(), entry.createdAt) }
    val subjects = when (change) {
        is TimelineChange.Mentions -> change.subjects
        is TimelineChange.Other -> change.subjects
        else -> emptyList()
    }
    val commits = when (change) {
        is TimelineChange.CommitMentions -> change.commits
        is TimelineChange.Other -> change.commits
        else -> emptyList()
    }
    if (subjects.isNotEmpty() || commits.isNotEmpty()) {
        Column(Modifier.padding(start = EVENT_INDENT, bottom = 8.dp)) {
            subjects.forEach { LinkedSubjectRow(it, conversation.repo) }
            CommitList(entry.id, commits)
        }
    }
    (change as? TimelineChange.Other)?.messageHtml?.let { MessageCard(it, conversation.repo) }
}

/** The round icon on the line with text next to it. */
@Composable
internal fun TimelineBadgeRow(icon: ImageVector, tone: EventTone, content: @Composable ColumnScope.() -> Unit) {
    val colors = PrimerTheme.colors
    val badge = when (tone) {
        EventTone.Default -> colors.component.timelineBadgeBg
        EventTone.Open -> colors.background.openEmphasis
        EventTone.Done -> colors.background.doneEmphasis
        EventTone.Closed -> colors.background.closedEmphasis
        EventTone.Neutral -> colors.background.neutralEmphasis
    }
    TimelineItem(
        icon = icon,
        iconColor = if (tone == EventTone.Default) colors.foreground.muted else colors.foreground.onEmphasis,
        badgeColor = badge,
        drawLineAbove = false,
        drawLineBelow = false,
        content = content,
    )
}

@Composable
private fun NewChangesRow(modifier: Modifier) {
    val color = PrimerTheme.colors.foreground.attention
    Row(modifier.fillMaxWidth().padding(TIMELINE_PADDING), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Divider(Modifier.weight(1f), PrimerTheme.colors.border.attentionEmphasis)
        Text("New changes since you last viewed", style = PrimerTheme.typography.caption, color = color)
        Divider(Modifier.weight(1f), PrimerTheme.colors.border.attentionEmphasis)
    }
}
