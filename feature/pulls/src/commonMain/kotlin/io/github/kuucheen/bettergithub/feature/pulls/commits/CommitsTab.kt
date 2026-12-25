package io.github.kuucheen.bettergithub.feature.pulls.commits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.conversation.CommitUi
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.feature.pulls.list.GHOST
import io.github.kuucheen.bettergithub.feature.pulls.shared.rememberCopy

/** The commits of a pull request, oldest first and grouped by day. */
@Composable
fun CommitsTab(repo: RepoId, model: CommitsModel, onShowChanges: (CommitUi) -> Unit) {
    val state by model.commits.state.collectAsStateWithLifecycle()
    val days = remember(state.items) { state.items.groupBy { it.commit.committedAt.formatDate() } }
    val list = rememberLazyListState()
    LoadMoreEffect(list, model.commits)
    Refreshable(state.refreshing, { model.commits.refresh() }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            days.forEach { (day, commits) ->
                item(key = "day-$day") {
                    Row(
                        Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        Octicon(Octicons.GitCommit16, null, tint = PrimerTheme.colors.foreground.muted)
                        Text("Commits on $day", color = PrimerTheme.colors.foreground.muted, style = PrimerTheme.typography.bodySmall)
                    }
                }
                items(commits, key = { it.commit.oid }) { commit ->
                    Divider()
                    CommitRow(repo, commit, onShowChanges = { onShowChanges(commit.commit) })
                    if (commit == commits.last()) Divider()
                }
            }
            pagedItems(
                state.copy(items = emptyList(), endReached = state.endReached),
                model.commits::retry,
                { it.commit.oid },
                empty = {},
            ) {}
        }
    }
}

@Composable
private fun CommitRow(repo: RepoId, entry: PullCommit, onShowChanges: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val muted = PrimerTheme.colors.foreground.muted
    val commit = entry.commit
    var expanded by rememberSaveable { mutableStateOf(false) }
    val menu = listOfNotNull(
        MenuItem(
            if (expanded) "Hide description" else "Show description",
            Octicons.Unfold16,
        ) { expanded = !expanded }.takeIf { entry.description.isNotEmpty() },
        MenuItem("Review these changes", Octicons.FileDiff16) { onShowChanges() },
        MenuItem("Browse files", Octicons.Code16) { navigator.navigate(Route.Tree(repo, commit.oid)) },
        MenuItem("Copy full SHA", Octicons.Copy16) { copy(commit.oid, "the commit hash") },
    )
    ActionListItem(
        onClick = { navigator.navigate(Route.Commit(repo, commit.oid)) },
        verticalAlignment = Alignment.Top,
        trailing = { ActionMenu(menu) { open -> KebabButton(open) } },
    ) {
        Text(commit.headline, style = PrimerTheme.typography.titleSmall)
        if (expanded) Text(entry.description, Modifier.padding(vertical = 6.dp), style = PrimerTheme.typography.codeInline, color = muted)
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Avatar(commit.author?.avatarUrl ?: commit.authorAvatarUrl, null, size = 18.dp)
            Text(
                "${commit.author?.displayName ?: commit.authorName ?: GHOST} committed ${commit.committedAt.relativeTime()}",
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.caption,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (commit.isVerified) Octicon(Octicons.Verified16, "Verified", tint = PrimerTheme.colors.foreground.success, size = 14.dp)
            commit.checks?.let { CheckIcon(it, size = 14.dp) }
            Text(commit.shortOid, style = PrimerTheme.typography.codeInline, color = muted)
        }
    }
}
