package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.DiffRange
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.code.diffFile
import io.github.kuucheen.bettergithub.core.code.pinchToResizeCode
import io.github.kuucheen.bettergithub.core.code.textOf
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullDetail
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullModels
import io.github.kuucheen.bettergithub.feature.pulls.list.chosen
import io.github.kuucheen.bettergithub.feature.pulls.review.CommentSheet
import io.github.kuucheen.bettergithub.feature.pulls.review.CommentTarget
import io.github.kuucheen.bettergithub.feature.pulls.review.PendingReviewBar
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewThread
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadCard
import io.github.kuucheen.bettergithub.feature.pulls.review.ThreadContext
import io.github.kuucheen.bettergithub.feature.pulls.review.place
import io.github.kuucheen.bettergithub.feature.pulls.shared.CountingScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The diff of all changed files with its review threads. [openedThread] is scrolled to as soon as its file is there. */
@Composable
internal fun FilesTab(
    pull: PullDetail,
    models: PullModels,
    context: ThreadContext,
    diff: DiffListState,
    openedThread: ReviewThread?,
    canComment: Boolean,
    onThreadShown: () -> Unit,
    onFinishReview: () -> Unit,
) {
    val model = models.files
    val version by model.version.collectAsStateWithLifecycle()
    val reviews by models.review.threads.state.collectAsStateWithLifecycle()
    val viewed by model.viewed.state.collectAsStateWithLifecycle()
    val isLoadingMore by model.isLoadingMore.collectAsStateWithLifecycle()
    val loader = remember(model, version) { model.files(version) }
    val state by loader.state.collectAsStateWithLifecycle()
    val files = rememberShownFiles(state.valueOrNull.orEmpty(), model)
    // Comments belong to the lines of the whole diff, other versions have different ones.
    val threads = reviews.valueOrNull?.threads.orEmpty().takeIf { version == DiffVersion.All }.orEmpty()
    val viewedPaths = viewed.valueOrNull.orEmpty()
    var target by remember { mutableStateOf<CommentTarget?>(null) }
    var isSplit by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(openedThread, files) {
        if (openedThread != null && files.any { it.path == openedThread.path }) {
            diff.scrollToThread(openedThread)
            onThreadShown()
        }
    }
    Column {
        FilesToolbar(pull, models, files, viewedPaths, threads, diff, isSplit, onSplitChange = { isSplit = it })
        LoadContent(loader, Modifier.weight(1f)) {
            val isIncomplete = isLoadingMore && version !is DiffVersion.SinceReview
            val choose = { chosen: CommentTarget -> target = chosen }
            val actions = fileActions(pull, model, version, diff, isSplit, onComment = choose.takeIf { canComment })
            DiffList(files, viewedPaths, threads, diff, isIncomplete, actions) {
                ThreadCard(it, context, Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
        val pending = reviews.valueOrNull?.takeIf { it.pendingReviewId != null }
        if (pending != null) PendingReviewBar(pending.pendingComments, onFinishReview)
        val canReview = canComment && pending == null && reviews.valueOrNull != null
        FilesBottomBar(diff, threads.size, onReview = onFinishReview.takeIf { canReview })
    }
    target?.let { chosen ->
        val lines = chosen.range?.takeIf { it.side == DiffSide.Right }
            ?.let { range -> files.firstOrNull { it.path == chosen.path }?.textOf(range) }
        CommentSheet(chosen, lines, context, onDismiss = { target = null }, onCommentOnFile = { target = CommentTarget(chosen.path, null) })
    }
}

/** The files, without changes of whitespace if the user doesn't want to see them. */
@Composable
private fun rememberShownFiles(files: List<DiffFile>, model: FilesModel): List<DiffFile> {
    val hidesWhitespace by model.hideWhitespace.flow.collectAsStateWithLifecycle()
    val filtered by produceState(files to files, files, hidesWhitespace) {
        value = files to if (hidesWhitespace) withContext(Dispatchers.Default) { files.map { it.withoutWhitespaceChanges() } } else files
    }
    // The state lags behind, and the files of another version must not appear meanwhile.
    val (source, result) = filtered
    return if (hidesWhitespace && source === files) result else files
}

/** What can be done with a file of the diff. Null where it isn't possible in the shown version. */
private class FileActions(
    val onViewedChange: ((DiffFile, Boolean) -> Unit)?,
    val onOpen: (DiffFile) -> Unit,
    val onComment: ((DiffFile, DiffRange?) -> Unit)?,
    val isSplit: Boolean,
)

@Composable
private fun fileActions(
    pull: PullDetail,
    model: FilesModel,
    version: DiffVersion,
    diff: DiffListState,
    isSplit: Boolean,
    onComment: ((CommentTarget) -> Unit)?,
): FileActions {
    val navigator = LocalNavigator.current
    val showsAll = version == DiffVersion.All
    return FileActions(
        onViewedChange = if (!showsAll) null else { file, isViewed ->
            model.setViewed(pull.id, file.path, isViewed)
            diff.setFolded(listOf(file.path), isViewed)
        },
        onOpen = { file ->
            val head = pull.head.repo
            val ref = (version as? DiffVersion.SingleCommit)?.sha ?: pull.head.sha
            // A deleted file only exists in the base branch.
            if (file.change == FileChange.Deleted || head == null) navigator.navigate(Route.File(pull.repo, pull.baseBranch, file.path))
            else navigator.navigate(Route.File(head, ref, file.path))
        },
        onComment = if (!showsAll || onComment == null) null else { file, range -> onComment(CommentTarget(file.path, range)) },
        isSplit = isSplit,
    )
}

@Composable
private fun DiffList(
    files: List<DiffFile>,
    viewed: Set<String>,
    threads: List<ReviewThread>,
    diff: DiffListState,
    isIncomplete: Boolean,
    actions: FileActions,
    threadCard: @Composable (ReviewThread) -> Unit,
) {
    val threadsByPath = remember(threads) { threads.groupBy { it.path } }
    val placements = remember(files, threadsByPath) { files.associate { it.path to it.place(threadsByPath[it.path].orEmpty()) } }
    LazyColumn(Modifier.fillMaxSize().pinchToResizeCode(), diff.list, contentPadding = PaddingValues(bottom = 24.dp)) {
        val scope = CountingScope(this)
        diff.clear()
        if (files.isEmpty()) scope.item(key = "empty") { Blankslate("No changes to show", icon = Octicons.FileDiff24) }
        files.forEach { file ->
            val placement = placements.getValue(file.path)
            val isViewed = file.path in viewed
            val isFolded = diff.isFolded(file, isViewed)
            val start = scope.count
            scope.diffFile(
                file,
                DiffFileOptions(
                    collapsed = isFolded,
                    onToggleCollapsed = { diff.setFolded(listOf(file.path), !isFolded) },
                    viewed = isViewed.takeIf { actions.onViewedChange != null },
                    onViewedChange = { actions.onViewedChange?.invoke(file, it) },
                    onOpenFile = { actions.onOpen(file) },
                    onComment = actions.onComment?.let { comment -> { side, first, last -> comment(file, DiffRange(side, first, last)) } },
                    annotatedLines = placement.atLines.keys,
                    annotation = { side, line -> Column { placement.atLines[side to line]?.forEach { threadCard(it) } } },
                    split = actions.isSplit,
                ),
            )
            diff.add(file, start, scope.count, placement, isFolded)
            val comment = actions.onComment?.takeIf { file.patch.isNullOrEmpty() && !isFolded }
            if (placement.belowFile.isNotEmpty() || comment != null) {
                scope.item(key = "below-${file.path}") {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        placement.belowFile.forEach { threadCard(it) }
                        if (comment != null) {
                            Button(
                                "Comment on this file",
                                { comment(file, null) },
                                Modifier.padding(horizontal = 12.dp),
                                leadingIcon = Octicons.Comment16,
                            )
                        }
                    }
                }
            }
        }
        if (isIncomplete) {
            scope.item(key = "more") { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) } }
        }
    }
}
