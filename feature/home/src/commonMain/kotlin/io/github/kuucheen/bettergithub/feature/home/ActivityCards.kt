package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.core.ui.titleText

private const val COLLAPSED_SUBJECTS = 3

/** One entry of the feed: who did what, followed by what it was done to. */
@Composable
fun ActivityCard(item: ActivityItem, model: ActivityModel, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        ActivityHeader(item)
        BorderBox {
            val collapsible = item.subjects.size > COLLAPSED_SUBJECTS + 1
            val visible = if (expanded || !collapsible) item.subjects else item.subjects.take(COLLAPSED_SUBJECTS)
            visible.forEachIndexed { index, subject ->
                if (index > 0) Divider()
                when (subject) {
                    is ActivitySubject.Repository -> RepositorySubject(subject, model)
                    is ActivitySubject.Release -> ReleaseSubject(subject)
                    is ActivitySubject.Conversation -> ConversationSubject(subject, model)
                    is ActivitySubject.Branch -> BranchSubject(subject)
                }
            }
            if (collapsible) {
                Divider()
                ShowMoreRow(if (expanded) "Show less" else "Show ${item.subjects.size - COLLAPSED_SUBJECTS} more", expanded) { expanded = !expanded }
            }
        }
    }
}

@Composable
private fun ActivityHeader(item: ActivityItem) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    var showActors by remember { mutableStateOf(false) }
    val actor = item.actors.first()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PrimerShape)
            .clickable { if (item.actors.size == 1) navigator.navigate(Route.User(actor.login)) else showActors = true }
            .heightIn(min = 44.dp)
            .padding(vertical = 8.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        if (item.actors.size == 1) Avatar(actor.avatarUrl, null, size = 32.dp) else AvatarStack(item.actors.map { it.avatarUrl }, size = 28.dp)
        Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    append(item.sentence())
                    addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), 0, item.actorNames().length)
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(item.sharedRepo, item.at.relativeTime()).joinToString(" · "),
                style = PrimerTheme.typography.caption,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
        }
    }
    if (showActors) {
        BottomSheet({ showActors = false }, title = item.action.kind.title) {
            item.actors.forEach { person ->
                UserRow(
                    UserSummary(person.login, name = null, avatarUrl = person.avatarUrl),
                    onClick = {
                        showActors = false
                        navigator.navigate(Route.User(person.login))
                    },
                )
            }
        }
    }
}

@Composable
private fun RepositorySubject(subject: ActivitySubject.Repository, model: ActivityModel) {
    val allDetails by model.details.collectAsStateWithLifecycle()
    val details = allDetails[subject.repo.key]
    RepoRow(
        repo = details?.summary?.copy(updatedAt = null) ?: RepoSummary(subject.repo, subject.description),
        trailing = details?.let {
            {
                IconButton(
                    if (it.isStarred) Octicons.StarFill16 else Octicons.Star16,
                    if (it.isStarred) "Unstar ${subject.repo}" else "Star ${subject.repo}",
                    onClick = { model.toggleStar(it) },
                    modifier = Modifier.offset(x = 12.dp),
                    tint = if (it.isStarred) PrimerTheme.colors.foreground.attention else PrimerTheme.colors.foreground.muted,
                    iconSize = 16.dp,
                )
            }
        },
    )
}

@Composable
private fun ReleaseSubject(release: ActivitySubject.Release) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = { navigator.navigate(Route.Release(release.repo, release.tag)) },
        leading = { Octicon(Octicons.Tag16, null, Modifier.padding(top = 2.dp), tint = PrimerTheme.colors.foreground.success) },
        verticalAlignment = Alignment.Top,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(release.name, Modifier.weight(1f, fill = false), style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (release.isPrerelease) Label("Pre-release", variant = LabelVariant.Attention)
        }
        if (release.name != release.tag) Text(release.tag, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1)
        release.notesHtml?.let {
            Box(Modifier.padding(top = 8.dp).heightIn(max = 160.dp).clipToBounds()) { GitHubHtml(it, repo = release.repo, compact = true) }
        }
    }
}

@Composable
private fun ConversationSubject(subject: ActivitySubject.Conversation, model: ActivityModel) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    val pulls by model.pulls.collectAsStateWithLifecycle()
    val preview = pulls[subject]
    val isPull = subject.title == null
    if (isPull) LaunchedEffect(subject) { model.loadPull(subject) }
    val state = subject.state ?: preview?.state
    ActionListItem(
        onClick = { navigator.navigate(subject.route(isPull)) },
        leading = {
            val modifier = Modifier.padding(top = 2.dp)
            when {
                subject.isDiscussion -> Octicon(Octicons.CommentDiscussion16, null, modifier, tint = colors.foreground.muted)
                state != null -> StateIcon(state, modifier)
                else -> Octicon(Octicons.GitPullRequest16, null, modifier, tint = colors.foreground.muted)
            }
        },
        verticalAlignment = Alignment.Top,
    ) {
        Text(titleText(subject.title ?: preview?.title ?: "Pull request #${subject.number}"), style = PrimerTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val caption = PrimerTheme.typography.caption
            Text("#${subject.number}", style = caption, color = colors.foreground.muted)
            if (preview != null) {
                Text("+${formatNumber(preview.additions)}", style = caption, color = colors.foreground.success)
                Text("−${formatNumber(preview.deletions)}", style = caption, color = colors.foreground.danger)
                if (preview.comments > 0) IconText("${preview.comments}", Octicons.Comment16)
            }
        }
        if (!subject.comment.isNullOrBlank()) {
            Text(
                subject.comment.asPreview(),
                Modifier.padding(top = 6.dp),
                style = PrimerTheme.typography.bodySmall,
                color = colors.foreground.muted,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun ActivitySubject.Conversation.route(isPull: Boolean): Route = when {
    isDiscussion -> Route.Discussion(repo, number)
    isPull || state in pullStates -> Route.Pull(repo, number, commentId = commentId)
    else -> Route.Issue(repo, number, commentId)
}

@Composable
private fun BranchSubject(branch: ActivitySubject.Branch) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = { navigator.navigate(Route.Commits(branch.repo, branch.name)) },
        leading = { Octicon(Octicons.RepoPush16, null, tint = PrimerTheme.colors.foreground.muted) },
    ) { BranchName(branch.name) }
}
