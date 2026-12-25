package io.github.kuucheen.bettergithub.feature.discussions.detail

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionCloseReason
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.AddDiscussionCommentMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.AddUpvoteMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.AssignableCategoriesQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.CloseDiscussionMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.DeleteDiscussionMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.MarkAnswerMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.RemoveUpvoteMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.ReopenDiscussionMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.UnmarkAnswerMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.UpdateDiscussionCategoryMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.UpdateDiscussionTitleMutation
import io.github.kuucheen.bettergithub.feature.discussions.graphql.VoteInPollMutation
import io.github.kuucheen.bettergithub.feature.discussions.toUi

/** What can be done with a discussion and its comments. Ids are node ids. All functions throw `GitHubException`. */
internal class DiscussionApi(private val github: GitHubClient) {
    /** Adds a comment, or a reply to the comment [replyTo]. */
    suspend fun comment(discussionId: String, body: String, replyTo: String? = null): ThreadUi =
        github.mutate(AddDiscussionCommentMutation(discussionId, body, replyTo)).addDiscussionComment?.comment?.threadFields?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't return the comment. Refresh to see if it was saved.")

    /** Works on discussions and comments. */
    suspend fun setUpvoted(id: String, upvoted: Boolean) {
        github.mutate(if (upvoted) AddUpvoteMutation(id) else RemoveUpvoteMutation(id))
    }

    suspend fun setAnswer(commentId: String, isAnswer: Boolean) {
        github.mutate(if (isAnswer) MarkAnswerMutation(commentId) else UnmarkAnswerMutation(commentId))
    }

    suspend fun vote(optionId: String): PollUi =
        github.mutate(VoteInPollMutation(optionId)).addDiscussionPollVote?.pollOption?.poll?.pollFields?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't return the poll. Refresh to see if your vote was counted.")

    suspend fun close(id: String, reason: DiscussionCloseReason) {
        github.mutate(CloseDiscussionMutation(id, reason))
    }

    suspend fun reopen(id: String) {
        github.mutate(ReopenDiscussionMutation(id))
    }

    suspend fun editTitle(id: String, title: String) {
        github.mutate(UpdateDiscussionTitleMutation(id, title))
    }

    suspend fun setCategory(id: String, category: CategoryUi) {
        github.mutate(UpdateDiscussionCategoryMutation(id, category.id))
    }

    /** The categories the viewer may put discussions in. */
    suspend fun categories(repo: RepoId): List<CategoryUi> =
        github.query(AssignableCategoriesQuery(repo.owner, repo.name)).repository?.discussionCategories?.nodes.orEmpty()
            .mapNotNull { it?.categoryFields?.toUi() }

    suspend fun delete(id: String) {
        github.mutate(DeleteDiscussionMutation(id))
    }
}
