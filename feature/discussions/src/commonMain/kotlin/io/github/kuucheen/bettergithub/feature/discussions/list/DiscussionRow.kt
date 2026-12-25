package io.github.kuucheen.bettergithub.feature.discussions.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.parseHexColor
import io.github.kuucheen.bettergithub.feature.discussions.CategoryEmoji
import io.github.kuucheen.bettergithub.feature.discussions.codeText

/** A discussion in a list. [showRepo] adds `owner/name` for lists across repositories. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscussionRow(
    discussion: DiscussionItem,
    onClick: () -> Unit,
    showRepo: Boolean,
    onLabelClick: ((LabelUi) -> Unit)? = null,
) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = {
            Box(
                Modifier.size(36.dp).background(PrimerTheme.colors.background.neutralMuted, RoundedCornerShape(6.dp)),
                Alignment.Center,
            ) { CategoryEmoji(discussion.category.emoji, size = 20.dp) }
        },
    ) {
        if (showRepo) {
            val place = "${discussion.repo} #${discussion.number}"
            Text(place, style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        Text(codeText(discussion.title), style = PrimerTheme.typography.titleSmall)
        if (discussion.labels.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                discussion.labels.forEach { label -> IssueLabel(label.name, label.color, onClick = onLabelClick?.let { { it(label) } }) }
            }
        }
        Text(discussion.subtitle, Modifier.padding(top = 4.dp), style = PrimerTheme.typography.caption, color = muted)
        FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) { DiscussionFacts(discussion) }
    }
}

/** What became of a discussion so far, as small icons with numbers. */
@Composable
private fun DiscussionFacts(discussion: DiscussionItem) {
    val colors = PrimerTheme.colors.foreground
    if (discussion.isClosed) IconText("Closed", Octicons.DiscussionClosed16, iconColor = colors.done)
    if (discussion.isAnswered) {
        IconText("Answered", Octicons.CheckCircleFill16, color = colors.success)
    } else if (discussion.category.isAnswerable) {
        IconText("Unanswered", Octicons.CheckCircle16)
    }
    IconText(formatCount(discussion.upvotes), Octicons.ArrowUp16)
    if (discussion.commentCount > 0) IconText(formatCount(discussion.commentCount), Octicons.Comment16)
}

/** The discussions maintainers put on top of the list, side by side. */
@Composable
internal fun PinnedDiscussions(pinned: List<PinnedDiscussion>, onOpen: (DiscussionItem) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        pinned.forEach { (discussion, gradient) ->
            BorderBox(
                Modifier.width(if (pinned.size == 1) 340.dp else 280.dp).fillMaxHeight().clip(PrimerShape).clickable { onOpen(discussion) },
            ) {
                val colors = gradient.mapNotNull(::parseHexColor)
                if (colors.size > 1) Spacer(Modifier.fillMaxWidth().height(6.dp).background(Brush.horizontalGradient(colors)))
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CategoryEmoji(discussion.category.emoji, Modifier.padding(top = 2.dp))
                        Text(
                            codeText(discussion.title),
                            Modifier.weight(1f),
                            style = PrimerTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(Modifier.padding(start = 26.dp), Arrangement.spacedBy(12.dp)) {
                        IconText(discussion.author.displayName, null, Modifier.weight(1f))
                        IconText(formatCount(discussion.upvotes), Octicons.ArrowUp16)
                        if (discussion.commentCount > 0) IconText(formatCount(discussion.commentCount), Octicons.Comment16)
                    }
                }
            }
        }
    }
}
