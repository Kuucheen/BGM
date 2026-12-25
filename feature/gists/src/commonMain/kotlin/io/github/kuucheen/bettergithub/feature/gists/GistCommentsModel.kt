package io.github.kuucheen.bettergithub.feature.gists

import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistCommentsQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Clock
import kotlin.time.Instant

/** [id] is the number that the REST API and links such as `#gistcomment-123` use. */
data class GistComment(
    val id: Long,
    val author: GistOwner,
    val body: String,
    val html: String,
    val createdAt: Instant,
    val editedAt: Instant?,
    val hiddenBecause: String?,
    val canUpdate: Boolean,
    val canDelete: Boolean,
)

enum class CommentOrder(val title: String) { Oldest("Oldest"), Newest("Newest") }

/** The comments below the gist called [name]. Changing them is only possible with the REST API. */
class GistCommentsModel(private val name: String, private val github: GitHubClient, private val drafts: DraftStore) : ScreenModel() {
    private val _order = MutableStateFlow(CommentOrder.Oldest)
    val order: StateFlow<CommentOrder> = _order.asStateFlow()

    val comments: Pager<GistComment> = pager(GistComment::id) { cursor ->
        val oldest = _order.value == CommentOrder.Oldest
        val query = if (oldest) GistCommentsQuery(name, PAGE, cursor, null, null) else GistCommentsQuery(name, null, null, PAGE, cursor)
        val page = github.query(query).viewer.gist?.comments ?: throw GitHubException.NotFound()
        val items = page.nodes.orEmpty().mapNotNull { it?.toComment() }
        val info = page.pageInfo
        Page(
            items = if (oldest) items else items.asReversed(),
            nextCursor = if (oldest) info.endCursor.takeIf { info.hasNextPage } else info.startCursor.takeIf { info.hasPreviousPage },
            totalCount = page.totalCount,
        )
    }

    var draft: String
        get() = drafts.get("gist-comment:$name")
        set(value) = drafts.set("gist-comment:$name", value)

    fun sortBy(order: CommentOrder) {
        if (order == _order.value) return
        _order.value = order
        comments.refresh(clear = true)
    }

    fun add(body: String, onAdded: () -> Unit) = action(SAVE) {
        github.post<Unit>("/gists/$name/comments", jsonBody("body" to body))
        draft = ""
        onAdded()
        // Shows the new comment without loading all pages before it.
        if (comments.state.value.endReached || _order.value == CommentOrder.Newest) comments.refresh() else sortBy(CommentOrder.Newest)
    }

    fun update(comment: GistComment, body: String, onSaved: () -> Unit) = action(SAVE) {
        github.patch<Unit>("/gists/$name/comments/${comment.id}", jsonBody("body" to body))
        val html = github.renderMarkdown(body)
        val updated = comment.copy(body = body, html = html, editedAt = Clock.System.now())
        comments.update { list -> list.map { if (it.id == comment.id) updated else it } }
        onSaved()
    }

    fun delete(comment: GistComment, onDeleted: () -> Unit) {
        val before = comments.state.value.items
        comments.update { it - comment }
        action("delete:${comment.id}", onError = { comments.update { before } }) {
            github.delete("/gists/$name/comments/${comment.id}")
            onDeleted()
        }
    }

    companion object {
        const val SAVE = "save"
        private const val PAGE = 30
    }
}

private fun GistCommentsQuery.Node.toComment(): GistComment? {
    return GistComment(
        id = databaseId?.toLong() ?: return null,
        author = author?.let { GistOwner(it.login, it.avatarUrl) } ?: GistOwner("ghost", null),
        body = body,
        html = bodyHTML,
        createdAt = createdAt,
        editedAt = lastEditedAt,
        hiddenBecause = if (isMinimized) minimizedReason ?: "hidden" else null,
        canUpdate = viewerCanUpdate,
        canDelete = viewerCanDelete,
    )
}
