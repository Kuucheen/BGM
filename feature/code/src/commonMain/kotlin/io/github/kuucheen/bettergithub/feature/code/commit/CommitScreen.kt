package io.github.kuucheen.bettergithub.feature.code.commit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.diff.CountingScope
import io.github.kuucheen.bettergithub.feature.code.diff.DiffHeader
import io.github.kuucheen.bettergithub.feature.code.diff.lineAt
import io.github.kuucheen.bettergithub.feature.code.diff.positionOf
import io.github.kuucheen.bettergithub.feature.code.diff.rememberDiffFilesState
import io.github.kuucheen.bettergithub.feature.code.shared.shortRef
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun CommitScreen(repo: RepoId, sha: String, model: CommitModel = koinViewModel { parametersOf(repo, sha) }) {
    val navigator = LocalNavigator.current
    val state by model.commit.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    val comments by model.comments.state.collectAsStateWithLifecycle()
    var target by rememberSaveable(stateSaver = CommentTarget.Saver) { mutableStateOf(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val closeEditor = {
        target = null
        editing = null
    }
    ShowMessages(model)
    Column {
        TopBar(
            title = "Commit ${shortRef(state.valueOrNull?.summary?.sha ?: sha)}",
            subtitle = "$repo",
            onBack = navigator::back,
            actions = { state.valueOrNull?.let { commit -> ActionMenu(commitMenu(repo, commit)) { open -> KebabButton(open) } } },
        )
        LoadContent(model.commit) { commit -> CommitContent(repo, commit, model, onComment = { target = it }, onEdit = { editing = it.id }) }
    }
    val edited = comments.valueOrNull?.find { it.id == editing }
    if (target != null || edited != null) {
        val drafts = koinInject<DraftStore>()
        val draftKey = "commit:$repo@$sha:" + (edited?.id ?: "${target?.path}:${target?.position}")
        val finish = {
            drafts.clear(draftKey)
            closeEditor()
        }
        CommentSheet(
            repo = repo,
            target = target ?: CommentTarget(),
            editing = edited,
            sending = CommitModel.COMMENT in running,
            draftKey = draftKey,
            onSend = { text ->
                if (edited != null) {
                    model.editComment(edited, text, finish)
                } else {
                    model.addComment(target ?: CommentTarget(), text, finish)
                }
            },
            onDismiss = closeEditor,
        )
    }
}

@Composable
private fun CommitContent(
    repo: RepoId,
    commit: CommitDetail,
    model: CommitModel,
    onComment: (CommentTarget) -> Unit,
    onEdit: (CommitComment) -> Unit,
) {
    val navigator = LocalNavigator.current
    val files by model.files.state.collectAsStateWithLifecycle()
    val commentState by model.comments.state.collectAsStateWithLifecycle()
    val comments = commentState.valueOrNull.orEmpty()
    val diff = rememberDiffFilesState()
    val canComment = rememberRepoHeader(repo)?.isArchived == false
    val total = commit.changedFiles ?: files.items.size
    val options = { file: DiffFile ->
        val lines = annotatedLines(file, comments)
        DiffFileOptions(
            collapsed = diff.isCollapsed(file),
            onToggleCollapsed = { diff.toggle(file) },
            onOpenFile = {
                val deleted = file.change == FileChange.Deleted
                navigator.navigate(Route.File(repo, if (deleted) commit.parents.firstOrNull() else commit.summary.sha, file.path))
            },
            onComment = file.patch?.takeIf { canComment }?.let { patch ->
                { side, _, line -> positionOf(patch, side, line)?.let { onComment(CommentTarget(file.path, it, line)) } }
            },
            annotatedLines = lines.keys,
            annotation = { side, line ->
                Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp)) {
                    lines[side to line].orEmpty().forEach { CommitCommentCard(repo, it, model, onEdit = { onEdit(it) }) }
                }
            },
        )
    }
    LoadMoreEffect(diff.list, model.files)
    LazyColumn(Modifier.fillMaxSize(), diff.list) {
        val scope = CountingScope(this)
        scope.item(key = "header") { CommitHeader(repo, commit, model) }
        scope.item(key = "summary") { DiffHeader(files.items, total, commit.additions, commit.deletions, diff) }
        diff.addFiles(scope, files.items, options)
        // Everything about the files is shown above, only the states of the list are left.
        scope.pagedItems(files.copy(items = emptyList()), model.files::retry, { it.path }, empty = {}) {}
        if (files.endReached) {
            val shown = files.items.flatMapTo(mutableSetOf()) { file -> annotatedLines(file, comments).values.flatten() }
            commentSection(repo, model, comments.filter { it !in shown }, onEdit, { onComment(CommentTarget()) }.takeIf { canComment })
        }
    }
}

/** The comments on lines of [file]. Those on lines that aren't part of the patch are missing. */
private fun annotatedLines(file: DiffFile, comments: List<CommitComment>): Map<Pair<DiffSide, Int>, List<CommitComment>> {
    val patch = file.patch ?: return emptyMap()
    return comments.filter { it.path == file.path && it.position != null }
        .mapNotNull { comment -> comment.position?.let { lineAt(patch, it) }?.let { it to comment } }
        .groupBy({ it.first }, { it.second })
}

private fun LazyListScope.commentSection(
    repo: RepoId,
    model: CommitModel,
    comments: List<CommitComment>,
    onEdit: (CommitComment) -> Unit,
    onAdd: (() -> Unit)?,
) {
    item(key = "comments") { SectionHeader("Comments", Modifier.padding(top = 16.dp), count = comments.size) }
    items(comments, key = { it.id }) { comment ->
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (comment.path != null) Text(
                comment.path,
                style = PrimerTheme.typography.codeInline,
                color = PrimerTheme.colors.foreground.muted,
            )
            CommitCommentCard(repo, comment, model, onEdit = { onEdit(comment) })
        }
    }
    if (onAdd != null) item(key = "add") { Button("Add a comment", onAdd, Modifier.padding(16.dp), leadingIcon = Octicons.Comment16) }
}

@Composable
private fun commitMenu(repo: RepoId, commit: CommitDetail): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val sha = commit.summary.sha
    val url = navigator.webUrl(Route.Commit(repo, sha))
    return listOfNotNull(
        MenuItem("Browse files", Octicons.Code16) { navigator.navigate(Route.Tree(repo, sha)) },
        MenuItem("History up to here", Octicons.History16) { navigator.navigate(Route.Commits(repo, sha)) },
        MenuItem("Copy full SHA", Octicons.Copy16, startsGroup = true) { copy(sha, "Copied the commit hash") },
        MenuItem("Copy message", Octicons.Copy16) { copy(commit.summary.message, "Copied the commit message") },
        MenuItem("Copy revert command", Octicons.Undo16, description = "GitHub can only revert pull requests") {
            copy(if (commit.parents.size > 1) "git revert -m 1 $sha" else "git revert $sha", "Copied the command")
        },
        url?.let { MenuItem("View patch", Octicons.Diff16, startsGroup = true) { navigator.openInBrowser("$it.patch") } },
        url?.let { MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(it) } },
        url?.let { MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(it) } },
    )
}
