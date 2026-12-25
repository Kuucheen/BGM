package io.github.kuucheen.bettergithub.feature.pulls.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.titleText

/** A pull request in a list. [showRepo] adds `owner/name` for lists across repositories. */
@Composable
fun PullRow(pull: PullSummary, modifier: Modifier = Modifier, showRepo: Boolean = false, onLabelClick: ((String) -> Unit)? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        modifier = modifier,
        onClick = { navigator.navigate(Route.Pull(pull.repo, pull.number)) },
        verticalAlignment = Alignment.Top,
        leading = { StateIcon(pull.state, Modifier.padding(top = 2.dp)) },
    ) {
        if (showRepo) MutedLine("${pull.repo}")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(titleText(pull.title), Modifier.weight(1f, fill = false), style = PrimerTheme.typography.titleSmall)
            pull.checks?.let { CheckIcon(it, Modifier.padding(top = 3.dp), 14.dp) }
        }
        MutedLine("#${pull.number} ${pull.description()}")
        if (pull.labels.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                pull.labels.forEach { label -> IssueLabel(label.name, label.color, onClick = onLabelClick?.let { { it(label.name) } }) }
            }
        }
        PullFacts(pull)
    }
}

@Composable
private fun MutedLine(text: String) {
    Text(
        text,
        Modifier.padding(top = 2.dp),
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun PullSummary.description(): String {
    val time = changedAt.relativeTime()
    return when (state) {
        SubjectState.PullMerged -> "by $author was merged $time"
        SubjectState.PullClosed -> "by $author was closed $time"
        else -> "opened $time by $author"
    }
}

@Composable
private fun PullFacts(pull: PullSummary) {
    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (pull.state == SubjectState.PullQueued) {
            IconText("Queued", Octicons.GitMergeQueue16, color = PrimerTheme.colors.foreground.attention)
        }
        if (pull.state == SubjectState.PullDraft) IconText("Draft", null)
        ReviewDecisionText(pull.reviewDecision, pull.state)
        pull.stack?.let { (position, size) -> IconText("$position of $size", Octicons.Stack16) }
        if (pull.comments > 0) IconText(formatCount(pull.comments), Octicons.Comment16)
        if (pull.linkedIssues > 0) IconText(formatCount(pull.linkedIssues), Octicons.IssueOpened16)
        pull.milestone?.let { IconText(it, Octicons.Milestone16, Modifier.widthIn(max = 160.dp)) }
        if (pull.assigneeAvatars.isNotEmpty()) AvatarStack(pull.assigneeAvatars, size = 18.dp)
        pull.otherBase?.let { BranchName(it) }
    }
}

@Composable
private fun ReviewDecisionText(decision: PullRequestReviewDecision?, state: SubjectState) {
    val colors = PrimerTheme.colors.foreground
    when (decision) {
        PullRequestReviewDecision.APPROVED -> IconText("Approved", Octicons.Check16, iconColor = colors.success)
        PullRequestReviewDecision.CHANGES_REQUESTED -> IconText("Changes requested", Octicons.FileDiff16, iconColor = colors.danger)
        // What a finished pull request would have needed is no longer interesting.
        PullRequestReviewDecision.REVIEW_REQUIRED ->
            if (state !in setOf(SubjectState.PullMerged, SubjectState.PullClosed)) {
                IconText("Review required", Octicons.DotFill16, iconColor = colors.attention)
            }
        else -> Unit
    }
}
