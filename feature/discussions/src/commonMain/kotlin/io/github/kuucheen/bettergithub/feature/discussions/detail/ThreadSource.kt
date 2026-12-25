package io.github.kuucheen.bettergithub.feature.discussions.detail

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.feature.discussions.graphql.CommentIndexQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.DiscussionThreadsQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.ThreadRepliesQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.ThreadsByIdQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList

/** The orders of comments on github.com. */
enum class CommentSort(val title: String) { Oldest("Oldest"), Newest("Newest"), Top("Top") }

/**
 * Loads the comments of the discussion with the node id [discussionId]. GitHub only gives them out by date. For everything
 * else a list of all comments without their texts is loaded first. All functions throw `GitHubException`.
 */
internal class ThreadSource(private val github: GitHubClient) {
    /** Ids of all comments, the ones with the most upvotes first. */
    private var ranking: List<String> = emptyList()

    suspend fun page(discussionId: String, sort: CommentSort, cursor: String?): Page<ThreadUi> = when (sort) {
        CommentSort.Oldest -> {
            val page = comments(DiscussionThreadsQuery(discussionId, first = PAGE_SIZE, after = cursor, last = null, before = null))
            Page(page.threads(), page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage })
        }
        CommentSort.Newest -> {
            val page = comments(DiscussionThreadsQuery(discussionId, first = null, after = null, last = PAGE_SIZE, before = cursor))
            Page(page.threads().reversed(), page.pageInfo.startCursor.takeIf { page.pageInfo.hasPreviousPage })
        }
        CommentSort.Top -> {
            if (cursor == null) ranking = index(discussionId, withReplies = false).toList().sortedByDescending { it.upvotes }.map { it.id }
            val start = cursor?.toInt() ?: 0
            val end = start + PAGE_SIZE
            Page(threads(ranking.drop(start).take(PAGE_SIZE)), "$end".takeIf { end < ranking.size })
        }
    }

    private suspend fun comments(query: DiscussionThreadsQuery): DiscussionThreadsQuery.Comments =
        github.query(query).node?.onDiscussion?.comments ?: throw GitHubException.NotFound()

    private fun DiscussionThreadsQuery.Comments.threads() = nodes.orEmpty().mapNotNull { it?.threadFields?.toUi() }

    private suspend fun threads(ids: List<String>): List<ThreadUi> =
        if (ids.isEmpty()) emptyList() else github.query(ThreadsByIdQuery(ids)).nodes.mapNotNull { it?.threadFields?.toUi() }

    /** The thread with the comment or reply that links call [databaseId], or null when it was deleted. */
    suspend fun find(discussionId: String, databaseId: Long): ThreadUi? {
        val id = index(discussionId, withReplies = true).firstOrNull { databaseId in it.databaseIds }?.id ?: return null
        val thread = threads(listOf(id)).firstOrNull() ?: return null
        return if (thread.contains(databaseId)) thread else earlierReplies(thread)
    }

    /** The [thread] with up to 100 more replies. */
    suspend fun earlierReplies(thread: ThreadUi): ThreadUi {
        val page = github.query(ThreadRepliesQuery(thread.id, thread.cursor)).node?.onDiscussionComment?.replies?.replyPage
            ?: throw GitHubException.NotFound()
        return thread.withEarlier(page.toThread(thread.top, shown = thread.replies.size))
    }

    private class IndexEntry(val id: String, val upvotes: Int, val databaseIds: List<Long>)

    private fun index(discussionId: String, withReplies: Boolean): Flow<IndexEntry> = flow {
        var cursor: String? = null
        do {
            val page = github.query(CommentIndexQuery(discussionId, cursor, withReplies)).node?.onDiscussion?.comments
                ?: throw GitHubException.NotFound()
            page.nodes.orEmpty().filterNotNull().forEach { node ->
                val replies = node.replies?.nodes.orEmpty().mapNotNull { it?.databaseId }
                emit(IndexEntry(node.id, node.upvoteCount, (replies + listOfNotNull(node.databaseId)).map(Int::toLong)))
            }
            cursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }
        } while (cursor != null)
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
