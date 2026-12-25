package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.titleText

/** An issue or pull request with its state. The repository is only named when it isn't [currentRepo]. */
@Composable
fun LinkedSubjectRow(
    subject: LinkedSubject,
    currentRepo: RepoId?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        modifier = modifier.fillMaxWidth().clip(PrimerShape).clickable { navigator.navigate(subject.route) }
            .heightIn(min = 44.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StateIcon(subject.state)
        val reference = if (subject.repo == currentRepo) "#${subject.number}" else "${subject.repo}#${subject.number}"
        Column(Modifier.weight(1f)) {
            Text(titleText(subject.title), style = PrimerTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(reference, style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        if (subject.isPrivate) Octicon(Octicons.Lock16, "Private", tint = muted)
        trailing?.invoke()
    }
}

private const val COLLAPSED_COMMITS = 8

/** Long lists of commits are cut off until the user asks for the rest. */
@Composable
internal fun CommitList(id: String, commits: List<CommitUi>) {
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    // Hiding a single commit wouldn't save any space.
    val visible = if (expanded || commits.size <= COLLAPSED_COMMITS + 1) commits else commits.take(COLLAPSED_COMMITS)
    // The author is already named above the list when there is only one.
    val showAvatars = commits.singleAuthor() == null
    visible.forEach { CommitRow(it, showAvatars) }
    val hidden = commits.size - visible.size
    if (hidden > 0) LinkText("Show $hidden more commits", { expanded = true }, Modifier.padding(vertical = 12.dp))
}

@Composable
private fun CommitRow(commit: CommitUi, showAvatar: Boolean) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        modifier = Modifier.fillMaxWidth().clip(PrimerShape).clickable { navigator.openUrl(commit.url) }.heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showAvatar) {
            Avatar(commit.author?.avatarUrl ?: commit.authorAvatarUrl, commit.author?.displayName ?: commit.authorName, size = 20.dp)
        }
        Text(commit.headline, Modifier.weight(1f), style = PrimerTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        commit.checks?.let { CheckIcon(it) }
        Text(commit.shortOid, style = PrimerTheme.typography.codeInline, color = muted)
    }
}

@Composable
internal fun CommitsRow(entry: TimelineEntry.Commits) {
    val author = entry.commits.singleAuthor()
    TimelineBadgeRow(Octicons.GitCommit16, EventTone.Default) {
        EventLine(author, commitsSentence(entry.commits, author != null), entry.createdAt)
    }
    Column(Modifier.padding(start = EVENT_INDENT)) { CommitList(entry.id, entry.commits) }
}

private class ReviewLook(val icon: ImageVector, val tone: EventTone, val text: String)

private fun TimelineEntry.Review.look(): ReviewLook = when (state) {
    PullRequestReviewState.APPROVED ->
        ReviewLook(Octicons.Check16, if (authorHasWriteAccess) EventTone.Open else EventTone.Default, "approved these changes")
    PullRequestReviewState.CHANGES_REQUESTED -> ReviewLook(Octicons.FileDiff16, EventTone.Closed, "requested changes")
    PullRequestReviewState.DISMISSED -> ReviewLook(Octicons.Eye16, EventTone.Default, "reviewed (dismissed)")
    PullRequestReviewState.PENDING -> ReviewLook(Octicons.Eye16, EventTone.Default, "started a review that isn't submitted yet")
    else -> ReviewLook(
        Octicons.Eye16,
        EventTone.Default,
        // Answers in a review thread are reviews without a text of their own.
        when {
            comment.body.isNotBlank() || commentCount == 0 -> "reviewed"
            commentCount == 1 -> "left a review comment"
            else -> "left $commentCount review comments"
        },
    )
}

@Composable
internal fun ReviewRow(entry: TimelineEntry.Review, conversation: Conversation) {
    val look = entry.look()
    TimelineBadgeRow(look.icon, look.tone) {
        val sentence = eventText {
            text(look.text)
            if (entry.teams.isNotEmpty()) {
                text(" on behalf of ")
                list(entry.teams) { strong(it) }
            }
        }
        EventLine(entry.comment.author, sentence, entry.submittedAt)
    }
    if (entry.comment.body.isNotBlank()) Column(Modifier.padding(vertical = 8.dp)) { CommentCard(entry.comment, conversation) }
}

@Composable
internal fun CommitThreadRow(entry: TimelineEntry.CommitThread, conversation: Conversation) {
    TimelineBadgeRow(Octicons.Comment16, EventTone.Default) {
        val sentence = eventText {
            text("commented on ")
            entry.path?.let { code(it, null); text(" in ") }
            code(entry.commit.shortOid, entry.commit.url)
        }
        EventLine(entry.comments.first().author, sentence, entry.createdAt)
    }
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        entry.comments.forEach { CommentCard(it, conversation) }
    }
}

/** The reason given for an event, such as dismissing a review. */
@Composable
internal fun MessageCard(html: String, repo: RepoId) {
    val colors = PrimerTheme.colors
    Box(
        Modifier.padding(vertical = 8.dp).fillMaxWidth().clip(PrimerShape).background(colors.background.default)
            .border(1.dp, colors.border.default, PrimerShape).padding(12.dp),
    ) { GitHubHtml(html, repo = repo, compact = true) }
}
