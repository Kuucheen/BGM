package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.code.diffFile
import io.github.kuucheen.bettergithub.core.code.pinchToResizeCode
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.feature.pulls.files.rememberDiffListState
import io.github.kuucheen.bettergithub.feature.pulls.merge.headline
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadPlacement
import io.github.kuucheen.bettergithub.feature.pulls.shared.CountingScope
import java.io.File

/** GitHub doesn't list more files of a comparison than this. */
private const val MOST_COMPARED_FILES = 300

/** The commits a new pull request would contain. */
@Composable
internal fun CommitPreview(comparison: PullComparison, repo: RepoId) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    LazyColumn(Modifier.fillMaxSize(), contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
        items(comparison.commits, key = { it.sha }) { commit ->
            ActionListItem(onClick = { navigator.navigate(Route.Commit(repo, commit.sha)) }) {
                Text(commit.message.headline, style = PrimerTheme.typography.titleSmall)
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Avatar(commit.avatarUrl, null, size = 18.dp)
                    val time = commit.date?.relativeTime().orEmpty()
                    Text(
                        "${commit.author} committed $time",
                        Modifier.weight(1f, fill = false),
                        style = PrimerTheme.typography.caption,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(commit.sha.take(7), style = PrimerTheme.typography.codeInline, color = muted)
                }
            }
            Divider()
        }
        if (comparison.commitCount > comparison.commits.size) {
            item(key = "limit") {
                val hidden = comparison.commitCount - comparison.commits.size
                Text("and ${plural(hidden, "more commit")}", Modifier.padding(16.dp), color = muted)
            }
        }
    }
}

/** The diff of a new pull request. */
@Composable
internal fun FilePreview(comparison: PullComparison, base: PullSide, head: PullSide) {
    val navigator = LocalNavigator.current
    val diff = rememberDiffListState()
    val noThreads = remember { ThreadPlacement(emptyMap(), emptyList()) }
    LazyColumn(Modifier.fillMaxSize().pinchToResizeCode(), diff.list, contentPadding = WindowInsets.navigationBars.asPaddingValues()) {
        val scope = CountingScope(this)
        diff.clear()
        if (comparison.files.size >= MOST_COMPARED_FILES) {
            scope.item(key = "limit") {
                Banner(
                    "GitHub only lists the first $MOST_COMPARED_FILES files of a comparison.",
                    Modifier.padding(16.dp),
                    BannerVariant.Warning,
                )
            }
        }
        comparison.files.forEach { file ->
            val isFolded = diff.isFolded(file, isViewed = false)
            val side = if (file.change == FileChange.Deleted) base else head
            val start = scope.count
            scope.diffFile(
                file,
                DiffFileOptions(
                    collapsed = isFolded,
                    onToggleCollapsed = { diff.setFolded(listOf(file.path), !isFolded) },
                    onOpenFile = { navigator.navigate(Route.File(side.repo, side.branch, file.path)) },
                ),
            )
            diff.add(file, start, scope.count, noThreads, isFolded)
        }
    }
}
