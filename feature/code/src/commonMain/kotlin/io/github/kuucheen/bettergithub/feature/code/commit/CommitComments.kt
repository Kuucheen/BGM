package io.github.kuucheen.bettergithub.feature.code.commit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.Comment
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ReactionBar
import io.github.kuucheen.bettergithub.core.ui.ReactionCount
import io.github.kuucheen.bettergithub.core.ui.UserLink
import io.github.kuucheen.bettergithub.feature.code.branches.of
import io.github.kuucheen.bettergithub.feature.code.graphql.AddCommitReactionMutation
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitCommentsQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.RemoveCommitReactionMutation
import kotlin.time.Instant
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.koin.compose.koinInject

@Immutable
data class CommitComment(
    val id: String,
    val number: Long,
    val login: String,
    val avatarUrl: String?,
    val body: String,
    val html: String,
    val date: Instant,
    val isEdited: Boolean,
    /** Null for comments on the commit as a whole. */
    val path: String?,
    val position: Int?,
    val url: String,
    val canUpdate: Boolean,
    val canDelete: Boolean,
    val reactions: List<ReactionCount>,
)

/** What a new comment is about: the whole commit, or a position in the patch of one file. */
@Immutable
data class CommentTarget(val path: String? = null, val position: Int? = null, val line: Int? = null) {
    companion object {
        val Saver = listSaver<CommentTarget?, Any?>(
            save = { target -> if (target == null) emptyList() else listOf(target.path, target.position, target.line) },
            restore = { (path, position, line) -> CommentTarget(path as String?, position as Int?, line as Int?) },
        )
    }
}

class CommitCommentStore(private val repo: RepoId, private val github: GitHubClient) {
    suspend fun load(commit: String): List<CommitComment> {
        val comments = mutableListOf<CommitComment>()
        var cursor: String? = null
        do {
            val page = github.query(CommitCommentsQuery(repo.owner, repo.name, "$commit^{commit}", cursor))
                .repository?.`object`?.onCommit?.comments ?: break
            page.nodes.orEmpty().mapNotNullTo(comments) { it?.toComment() }
            cursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }
        } while (cursor != null)
        return comments
    }

    suspend fun add(commit: String, target: CommentTarget, text: String) {
        val body = buildJsonObject {
            put("body", text)
            target.path?.let { put("path", it) }
            target.position?.let { put("position", it) }
        }
        github.post<Unit>("repos/$repo/commits/$commit/comments", body)
    }

    suspend fun edit(comment: CommitComment, text: String) =
        github.patch<Unit>("repos/$repo/comments/${comment.number}", buildJsonObject { put("body", text) })

    suspend fun delete(comment: CommitComment) = github.delete("repos/$repo/comments/${comment.number}")

    /** Adds the reaction of the user, or takes it back. */
    suspend fun toggle(comment: CommitComment, reaction: Reaction) {
        val reacted = comment.reactions.any { it.reaction == reaction && it.viewerHasReacted }
        if (reacted) {
            github.mutate(RemoveCommitReactionMutation(comment.id, reaction.content))
        } else {
            github.mutate(AddCommitReactionMutation(comment.id, reaction.content))
        }
    }
}

private fun CommitCommentsQuery.Node.toComment() = CommitComment(
    id = id,
    number = databaseId?.toLong() ?: 0,
    login = author?.login ?: "ghost",
    avatarUrl = author?.avatarUrl,
    body = body,
    html = bodyHTML,
    date = createdAt,
    isEdited = lastEditedAt != null,
    path = path,
    position = position,
    url = url,
    canUpdate = viewerCanUpdate,
    canDelete = viewerCanDelete,
    reactions = reactionGroups.orEmpty().mapNotNull { group ->
        Reaction.of(group.content)?.let { ReactionCount(it, group.reactors.totalCount, group.viewerHasReacted) }
    },
)

@Composable
fun CommitCommentCard(repo: RepoId, comment: CommitComment, model: CommitModel, onEdit: () -> Unit, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf(false) }
    val menu = listOfNotNull(
        MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(comment.url) },
        if (comment.canUpdate) MenuItem("Edit", Octicons.Pencil16, onClick = onEdit) else null,
        if (comment.canDelete) MenuItem("Delete", Octicons.Trash16, danger = true, startsGroup = true) { deleting = true } else null,
    )
    BorderBox(modifier, header = {
        UserLink(comment.login, comment.avatarUrl)
        Text(
            comment.date.relativeTime() + if (comment.isEdited) " · edited" else "",
            Modifier.weight(1f).padding(start = 8.dp),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
        )
        ActionMenu(menu) { open -> KebabButton(open) }
    }) {
        GitHubHtml(comment.html, Modifier.fillMaxWidth().padding(16.dp), repo = repo)
        ReactionBar(comment.reactions, { model.toggleReaction(comment, it) }, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp))
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete comment?",
            text = "Are you sure you want to delete this comment? This can't be undone.",
            confirmText = "Delete",
            onConfirm = { model.deleteComment(comment) },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

/** Writes a new comment, or changes [editing]. */
@Composable
fun CommentSheet(
    repo: RepoId,
    target: CommentTarget,
    editing: CommitComment?,
    sending: Boolean,
    draftKey: String,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val drafts = koinInject<DraftStore>()
    var text by rememberSaveable(draftKey) { mutableStateOf(drafts.get(draftKey).ifEmpty { editing?.body.orEmpty() }) }
    val title = when {
        editing != null -> "Edit comment"
        target.line != null -> "Comment on line ${target.line}"
        else -> "Add a comment"
    }
    BottomSheet(onDismiss, title) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            MarkdownEditor(
                text,
                {
                    text = it
                    drafts.set(draftKey, it)
                },
                Modifier.fillMaxWidth(),
                repo = repo,
                enabled = !sending,
            )
            Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
                Button("Cancel", onDismiss)
                Button(
                    if (editing != null) "Update comment" else "Comment",
                    { onSend(text) },
                    variant = ButtonVariant.Primary,
                    enabled = text.isNotBlank(),
                    loading = sending,
                )
            }
        }
    }
}
