package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullDetail
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullModels
import io.github.kuucheen.bettergithub.feature.pulls.list.chosen
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import io.github.kuucheen.bettergithub.feature.pulls.merge.headline
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import kotlinx.coroutines.launch

/** Room for the header of a file, which stays at the top while scrolling and would cover what is jumped to. */
private val FILE_HEADER_HEIGHT = 56.dp

/** File tree, shown version, progress and settings above the diff. */
@Composable
internal fun FilesToolbar(
    pull: PullDetail,
    models: PullModels,
    files: List<DiffFile>,
    viewed: Set<String>,
    threads: List<ReviewThread>,
    diff: DiffListState,
    isSplit: Boolean,
    onSplitChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val version by models.files.version.collectAsStateWithLifecycle()
    val hidesWhitespace by models.files.hideWhitespace.flow.collectAsStateWithLifecycle()
    var showsTree by remember { mutableStateOf(false) }
    var choosesVersion by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        Arrangement.spacedBy(4.dp),
        Alignment.CenterVertically,
    ) {
        IconButton(Octicons.FileDirectory16, "Show file tree", { showsTree = true }, enabled = files.isNotEmpty())
        Row(Modifier.weight(1f)) { FilterChip(version.title, version != DiffVersion.All, { choosesVersion = true }) }
        if (version == DiffVersion.All && pull.changedFiles > 0) ViewedProgress(viewed.size, pull.changedFiles)
        val paths = files.map { it.path }
        val settings = listOf(
            MenuItem(
                "Hide whitespace",
                Octicons.Diff16,
                selected = hidesWhitespace,
            ) { models.files.hideWhitespace.value = !hidesWhitespace },
            MenuItem("Split view", Octicons.Columns16, selected = isSplit) { onSplitChange(!isSplit) },
            MenuItem("Collapse all files", Octicons.Fold16, startsGroup = true) { diff.setFolded(paths, true) },
            MenuItem("Expand all files", Octicons.Unfold16) { diff.setFolded(paths, false) },
        )
        ActionMenu(settings) { IconButton(Octicons.Gear16, "Diff settings", it) }
    }
    Divider()
    if (showsTree) {
        val comments = threads.groupBy { it.path }.mapValues { (_, inFile) -> inFile.sumOf { it.comments.size } }
        FileTreeSheet(
            files,
            viewed,
            comments,
            onSelect = { scope.launch { diff.scrollToFile(it.path) } },
            onDismiss = { showsTree = false },
        )
    }
    if (choosesVersion) VersionPanel(pull, models, version, onDismiss = { choosesVersion = false })
}

private val DiffVersion.title: String
    get() = when (this) {
        DiffVersion.All -> "All commits"
        is DiffVersion.SinceReview -> "Since your last review"
        is DiffVersion.SingleCommit -> sha.take(7)
    }

@Composable
private fun ViewedProgress(viewed: Int, total: Int) {
    Column(Modifier.width(IntrinsicSize.Max).widthIn(min = 72.dp), Arrangement.spacedBy(4.dp)) {
        Text("$viewed / $total viewed", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1)
        ProgressBar(viewed.toFloat() / total, Modifier.fillMaxWidth(), height = 4.dp)
    }
}

/** Chooses between all changes, those since the last review and those of a single commit. */
@Composable
private fun VersionPanel(pull: PullDetail, models: PullModels, selected: DiffVersion, onDismiss: () -> Unit) {
    val commits by models.commits.commits.state.collectAsStateWithLifecycle()
    val sinceReview = pull.lastReviewedSha?.let { DiffVersion.SinceReview(it, pull.head.sha) }
    val single = commits.items.map { DiffVersion.SingleCommit(it.commit.oid, it.commit.headline) }
    SelectPanel(
        title = "Changes from",
        items = listOfNotNull(DiffVersion.All, sinceReview) + single,
        selected = setOf(selected),
        onApply = { chosen -> chosen.firstOrNull()?.let(models.files::show) },
        onDismiss = onDismiss,
        searchText = { if (it is DiffVersion.SingleCommit) "${it.headline} ${it.sha}" else it.title },
        multiSelect = false,
        loading = commits.items.isEmpty() && commits.loading,
        placeholder = "Filter commits",
        emptyText = "No commits match",
        footer = if (commits.endReached) {
            null
        } else {
            { Button("Load more commits", models.commits.commits::loadMore, Modifier.fillMaxWidth(), loading = commits.loading) }
        },
    ) { version ->
        Column {
            Text((version as? DiffVersion.SingleCommit)?.headline ?: version.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (version is DiffVersion.SingleCommit) {
                Text(version.sha.take(7), style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
}

/** Jumps between files and conversations within reach of the thumb. A null [onReview] hides the button for a new review. */
@Composable
internal fun FilesBottomBar(diff: DiffListState, threads: Int, onReview: (() -> Unit)?) {
    val scope = rememberCoroutineScope()
    val headerHeight = with(LocalDensity.current) { FILE_HEADER_HEIGHT.roundToPx() }
    Column(Modifier.background(PrimerTheme.colors.background.default).windowInsetsPadding(WindowInsets.navigationBars)) {
        Divider(color = PrimerTheme.colors.border.default)
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Octicons.ArrowUp16, "Previous file", { scope.launch { diff.scrollToPreviousFile() } })
            IconButton(Octicons.ArrowDown16, "Next file", { scope.launch { diff.scrollToNextFile() } })
            if (threads > 0) {
                Button(
                    "$threads",
                    { scope.launch { diff.scrollToNextThread(headerHeight) } },
                    Modifier.padding(start = 4.dp).semantics { contentDescription = "Next conversation, $threads in total" },
                    variant = ButtonVariant.Invisible,
                    leadingIcon = Octicons.Comment16,
                )
            }
            Spacer(Modifier.weight(1f))
            if (onReview != null) Button("Review changes", onReview, Modifier.padding(end = 8.dp), variant = ButtonVariant.Primary)
        }
    }
}
