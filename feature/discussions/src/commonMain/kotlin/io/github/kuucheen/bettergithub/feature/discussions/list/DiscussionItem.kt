package io.github.kuucheen.bettergithub.feature.discussions.list

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.SearchDiscussionsQuery
import io.github.kuucheen.bettergithub.feature.discussions.graphql.fragment.ListDiscussion
import io.github.kuucheen.bettergithub.feature.discussions.toUi
import kotlin.time.Instant

/** A discussion in a list. */
@Immutable
data class DiscussionItem(
    val id: String,
    val repo: RepoId,
    val number: Int,
    val title: String,
    val author: ActorUi,
    val category: CategoryUi,
    val createdAt: Instant,
    val isClosed: Boolean,
    val isAnswered: Boolean,
    val isPoll: Boolean,
    val upvotes: Int,
    val commentCount: Int,
    val labels: List<LabelUi>,
) {
    val route: Route get() = Route.Discussion(repo, number)

    /** `octocat asked 3 days ago in Q&A`, the way github.com describes discussions in lists. */
    val subtitle: String
        get() {
            val verb = if (category.isAnswerable) "asked" else if (isPoll) "started a poll" else "started"
            return "${author.displayName} $verb ${createdAt.relativeTime()} in ${category.name}"
        }
}

internal fun ListDiscussion.toItem() = DiscussionItem(
    id = id,
    repo = RepoId(repository.owner.login, repository.name),
    number = number,
    title = title,
    author = author?.actorFields?.toUi() ?: ActorUi.Ghost,
    category = category.categoryFields.toUi(),
    createdAt = createdAt,
    isClosed = closed,
    isAnswered = isAnswered == true,
    isPoll = poll != null,
    upvotes = upvoteCount,
    commentCount = comments.totalCount,
    labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
)

/** One page of a search in GitHub's syntax. */
internal suspend fun GitHubClient.searchDiscussions(search: String, cursor: String?): Page<DiscussionItem> {
    val result = query(SearchDiscussionsQuery(search, cursor)).search
    return Page(
        items = result.nodes.orEmpty().mapNotNull { it?.listDiscussion?.toItem() },
        nextCursor = result.pageInfo.endCursor.takeIf { result.pageInfo.hasNextPage },
        totalCount = result.discussionCount,
    )
}
