package io.github.kuucheen.bettergithub.feature.code.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.rememberCopy

/**
 * A commit in a list. The `…` button unfolds the rest of the message, a long press offers more.
 * In the history of one file, [filePath] leads straight to that file as it was after the commit.
 */
@Composable
fun CommitListItem(repo: RepoId, commit: CommitSummary, modifier: Modifier = Modifier, filePath: String? = null) {
    val navigator = LocalNavigator.current
    var expanded by remember { mutableStateOf(false) }
    ActionMenu(commitMenu(repo, commit, filePath), modifier) { openMenu ->
        ActionListItem(
            onClick = { navigator.navigate(Route.Commit(repo, commit.sha)) },
            onLongClick = openMenu,
            verticalAlignment = Alignment.Top,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    commit.headline.ifEmpty { "(no message)" },
                    Modifier.weight(1f, fill = false),
                    style = PrimerTheme.typography.titleSmall,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (commit.body.isNotEmpty()) MessageToggle(expanded) { expanded = !expanded }
            }
            if (expanded) {
                Text(
                    commit.body,
                    Modifier.padding(vertical = 6.dp),
                    style = PrimerTheme.typography.codeInline,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
            Spacer(Modifier.height(6.dp))
            CommitFacts(commit)
        }
    }
}

/** Who, when, and in which condition. */
@Composable
private fun CommitFacts(commit: CommitSummary) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        AvatarStack(commit.authors.mapNotNull { it.avatarUrl }, size = 18.dp)
        Text(
            "${commit.authors.names()} committed ${commit.date.relativeTime()}",
            Modifier.weight(1f),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (commit.commentCount > 0) IconText("${commit.commentCount}", Octicons.Comment16)
        if (commit.isVerified) Octicon(Octicons.Verified16, "Verified", tint = PrimerTheme.colors.foreground.success, size = 14.dp)
        commit.checks?.let { CheckIcon(it, size = 14.dp) }
        Text(commit.shortSha, style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.muted)
    }
}

/** The small `…` button that shows or hides the description of a commit. */
@Composable
private fun MessageToggle(expanded: Boolean, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Row(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide description" else "Show description", onClick = onClick)
            .padding(4.dp)
            .background(if (expanded) colors.background.accentMuted else colors.background.neutralMuted, RoundedCornerShape(4.dp))
            .size(width = 22.dp, height = 13.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) { Octicon(Octicons.Ellipsis16, null, Modifier.width(16.dp), colors.foreground.muted) }
}

@Composable
private fun commitMenu(repo: RepoId, commit: CommitSummary, filePath: String?): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    return listOfNotNull(
        filePath?.let { path ->
            MenuItem("View file at this point", Octicons.FileCode16) { navigator.navigate(Route.File(repo, commit.sha, path)) }
        },
        MenuItem("Browse files", Octicons.Code16) { navigator.navigate(Route.Tree(repo, commit.sha)) },
        MenuItem("Copy full SHA", Octicons.Copy16, startsGroup = true) { copy(commit.sha, "Copied the commit hash") },
        MenuItem("Copy message", Octicons.Copy16) { copy(commit.message, "Copied the commit message") },
        MenuItem("Share", Octicons.ShareAndroid16) { navigator.webUrl(Route.Commit(repo, commit.sha))?.let(navigator::share) },
    )
}
