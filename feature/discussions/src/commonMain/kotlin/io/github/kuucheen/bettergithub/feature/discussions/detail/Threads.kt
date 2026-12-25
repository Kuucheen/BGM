package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.ReplyFields
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.ReplyPage
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.ThreadFields

/** A comment on a discussion or a reply to one, with what only exists in discussions. */
@Immutable
data class ReplyUi(
    val comment: CommentUi,
    val upvotes: Upvotes,
    val isAnswer: Boolean = false,
    val canMarkAsAnswer: Boolean = false,
    val canUnmarkAsAnswer: Boolean = false,
    /** Deleted comments stay as long as they have replies. */
    val isDeleted: Boolean = false,
) {
    val id: String get() = comment.id

    /** Only one comment can be the answer, so choosing another one also changes the comment that was it before. */
    fun withAnswer(answerId: String?): ReplyUi =
        if (isAnswer == (id == answerId)) {
            this
        } else {
            copy(isAnswer = !isAnswer, canMarkAsAnswer = canUnmarkAsAnswer, canUnmarkAsAnswer = canMarkAsAnswer)
        }
}

/** A comment with its last [replies]. [hidden] older ones can be loaded with [cursor]. */
@Immutable
data class ThreadUi(val top: ReplyUi, val replies: List<ReplyUi> = emptyList(), val hidden: Int = 0, val cursor: String? = null) {
    val id: String get() = top.id
    val replyCount: Int get() = replies.size + hidden

    /** [databaseId] is the number in links to comments. */
    fun contains(databaseId: Long): Boolean = (replies + top).any { it.comment.databaseId == databaseId }

    fun containsId(commentId: String): Boolean = id == commentId || replies.any { it.id == commentId }

    /** Changes a comment of this thread, or removes it when [change] returns null. Without any comments left the result is null. */
    fun changeComment(commentId: String, change: (ReplyUi) -> ReplyUi?): ThreadUi? = when {
        commentId == id -> change(top)?.let { copy(top = it) } ?: takeIf { replyCount > 0 }?.copy(top = top.copy(isDeleted = true))
        else -> copy(replies = replies.mapNotNull { if (it.id == commentId) change(it) else it })
    }

    fun withAnswer(answerId: String?) = copy(top = top.withAnswer(answerId), replies = replies.map { it.withAnswer(answerId) })

    /** Puts replies from before the ones that are already here in front of them. */
    fun withEarlier(earlier: ThreadUi): ThreadUi =
        copy(replies = earlier.replies.filter { !containsId(it.id) } + replies, hidden = earlier.hidden, cursor = earlier.cursor)
}

internal fun ReplyFields.toUi() = ReplyUi(
    comment = commentFields.toUi(),
    upvotes = Upvotes(upvoteCount, viewerHasUpvoted, viewerCanUpvote),
    isAnswer = isAnswer,
    canMarkAsAnswer = viewerCanMarkAsAnswer,
    canUnmarkAsAnswer = viewerCanUnmarkAsAnswer,
    isDeleted = deletedAt != null,
)

internal fun ThreadFields.toUi(): ThreadUi = replies.replyPage.toThread(replyFields.toUi())

/** [shown] is how many of the later replies are on the screen already. */
internal fun ReplyPage.toThread(top: ReplyUi, shown: Int = 0): ThreadUi {
    val replies = nodes.orEmpty().mapNotNull { it?.replyFields?.toUi() }
    val hidden = if (pageInfo.hasPreviousPage) (totalCount - replies.size - shown).coerceAtLeast(1) else 0
    return ThreadUi(top, replies, hidden, pageInfo.startCursor)
}
