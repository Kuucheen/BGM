package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeLabel
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LabelInfo
import io.github.kuucheen.bettergithub.core.ui.SubjectRow
import io.github.kuucheen.bettergithub.core.ui.SubjectSummary
import io.github.kuucheen.bettergithub.core.ui.titleText

/** An issue in a list. [selected] is null unless the user is choosing several issues. */
@Composable
internal fun IssueRow(
    issue: IssueItem,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    showRepo: Boolean,
    selected: Boolean? = null,
    onLabelClick: ((String) -> Unit)? = null,
) {
    val background = if (selected == true) PrimerTheme.colors.background.accentMuted else Color.Transparent
    Row(Modifier.fillMaxWidth().background(background), verticalAlignment = Alignment.Top) {
        if (selected != null) Checkbox(selected, { onClick() }, Modifier.padding(start = 12.dp, top = 7.dp))
        SubjectRow(
            subject = issue.toSummary(),
            onClick = onClick,
            modifier = Modifier.weight(1f),
            showRepo = showRepo,
            onLongClick = onLongClick,
            onLabelClick = onLabelClick.takeIf { selected == null },
            badges = issue.type?.let { type -> { IssueTypeLabel(type) } },
        ) {
            if (issue.subIssues.total > 0) IconText("${issue.subIssues.completed}/${issue.subIssues.total}", Octicons.IssueTracks16)
            if (issue.linkedPulls > 0) IconText("${issue.linkedPulls}", Octicons.GitPullRequest16)
        }
    }
}

private fun IssueItem.toSummary() = SubjectSummary(
    repo = subject.repo,
    number = subject.number,
    title = subject.title,
    state = subject.state,
    subtitle = listOfNotNull(subtitle, milestone?.title).joinToString(" · "),
    labels = labels.map { LabelInfo(it.name, it.color) },
    commentCount = commentCount,
    assigneeAvatars = assignees.mapNotNull { it.avatarUrl },
)

/** The issues maintainers put on top of the list, side by side. */
@Composable
internal fun PinnedIssues(issues: List<IssueItem>, onOpen: (IssueItem) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        issues.forEach { issue ->
            BorderBox(
                Modifier.width(if (issues.size == 1) 340.dp else 280.dp).fillMaxHeight().clip(PrimerShape).clickable { onOpen(issue) },
            ) {
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StateIcon(issue.subject.state, Modifier.padding(top = 2.dp))
                        Text(
                            titleText(issue.subject.title),
                            Modifier.weight(1f),
                            style = PrimerTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Octicon(Octicons.Pin16, "Pinned", tint = PrimerTheme.colors.foreground.muted)
                    }
                    Row(Modifier.padding(start = 24.dp), Arrangement.spacedBy(12.dp)) {
                        IconText("#${issue.subject.number} opened by ${issue.author}", null, Modifier.weight(1f))
                        if (issue.commentCount > 0) IconText(formatCount(issue.commentCount), Octicons.Comment16)
                    }
                }
            }
        }
    }
}
