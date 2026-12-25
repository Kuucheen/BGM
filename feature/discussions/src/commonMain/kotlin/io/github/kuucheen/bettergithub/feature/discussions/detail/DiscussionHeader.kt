package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionCloseReason
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.feature.discussions.CategoryEmoji
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.codeText

/** Title, state, category and labels. The author is next to the text right below. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiscussionHeader(discussion: DiscussionDetails, onOpenCategory: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    val title = codeText(discussion.title)
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SelectionContainer {
            Text(
                buildAnnotatedString {
                    append(title)
                    withStyle(SpanStyle(color = muted)) { append(" #${discussion.metadata.subject.number}") }
                },
                style = PrimerTheme.typography.titleLarge,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            discussion.stateLook()?.let { (text, icon, color) -> StateLabel(text, icon, color) }
            CategoryChip(discussion.category, onOpenCategory)
            if (discussion.category.isAnswerable && discussion.answer == null) IconText("Unanswered", Octicons.CheckCircle16)
            if (discussion.metadata.isLocked) IconText("Locked", Octicons.Lock16)
        }
        if (discussion.metadata.labels.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                discussion.metadata.labels.forEach { IssueLabel(it.name, it.color) }
            }
        }
    }
}

/** Open discussions without an answer have no state on github.com either. */
@Composable
private fun DiscussionDetails.stateLook(): Triple<String, ImageVector, Color>? {
    val colors = PrimerTheme.colors.background
    return when {
        isClosed -> when (closeReason) {
            DiscussionCloseReason.OUTDATED -> Triple("Closed as outdated", Octicons.DiscussionOutdated16, colors.neutralEmphasis)
            DiscussionCloseReason.DUPLICATE -> Triple("Closed as duplicate", Octicons.DiscussionDuplicate16, colors.neutralEmphasis)
            else -> Triple("Closed", Octicons.DiscussionClosed16, colors.doneEmphasis)
        }
        answer != null -> Triple("Answered", Octicons.CheckCircle16, colors.successEmphasis)
        else -> null
    }
}

@Composable
private fun CategoryChip(category: CategoryUi, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).border(1.dp, PrimerTheme.colors.border.default, CircleShape).clickable(onClick = onClick)
            .heightIn(min = 30.dp).padding(horizontal = 10.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        CategoryEmoji(category.emoji, size = 16.dp)
        Text(category.name, style = PrimerTheme.typography.button, maxLines = 1)
    }
}
