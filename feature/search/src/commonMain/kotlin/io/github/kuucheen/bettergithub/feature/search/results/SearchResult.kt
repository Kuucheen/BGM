package io.github.kuucheen.bettergithub.feature.search.results

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.core.ui.LabelInfo
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.SubjectSummary
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchDiscussionsQuery
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.IssueInfo
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.Match
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.PersonInfo
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.PullInfo
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.RepositoryInfo
import io.github.kuucheen.bettergithub.feature.search.graphql.fragment.RepositoryName
import kotlin.time.Instant

/** One entry of the results. [key] is unique within one list. */
@Immutable
sealed interface SearchResult {
    val key: String
}

data class RepositoryResult(val id: String, val isStarred: Boolean, val summary: RepoSummary) : SearchResult {
    override val key get() = id

    fun starred(star: Boolean) = copy(isStarred = star, summary = summary.copy(stars = summary.stars + if (star) 1 else -1))
}

/** A file. [sha] is the commit GitHub indexed, which line numbers refer to. */
data class CodeResult(val repo: RepoId, val ownerAvatarUrl: String, val path: String, val sha: String?, val fragments: List<HighlightedText>) : SearchResult {
    override val key get() = "$repo/$path"
}

data class ConversationResult(val summary: SubjectSummary, val isPull: Boolean, val match: HighlightedText?) : SearchResult {
    override val key get() = "${summary.repo}#${summary.number}"
}

data class DiscussionResult(
    val repo: RepoId,
    val number: Int,
    val title: String,
    val subtitle: String,
    val isAnswered: Boolean,
    val commentCount: Int,
    val match: HighlightedText?,
) : SearchResult {
    override val key get() = "$repo#$number"
}

data class PersonResult(val user: UserSummary, val location: String?) : SearchResult {
    override val key get() = user.login
}

data class CommitResult(
    val repo: RepoId,
    val sha: String,
    val title: String,
    val author: String,
    val avatarUrl: String?,
    val date: Instant,
) : SearchResult {
    override val key get() = "$repo@$sha"
}

data class TopicResult(val name: String, val title: String, val description: String?, val isFeatured: Boolean, val isCurated: Boolean) : SearchResult {
    override val key get() = name
}

val RepositoryName.id: RepoId get() = RepoId(owner.login, name)

fun RepositoryInfo.toResult() = RepositoryResult(
    id = id,
    isStarred = viewerHasStarred,
    summary = RepoSummary(
        repo = RepoId(owner.login, name),
        description = description,
        isPrivate = isPrivate,
        isFork = isFork,
        isArchived = isArchived,
        language = primaryLanguage?.name,
        languageColor = primaryLanguage?.color,
        stars = stargazerCount,
        forks = forkCount,
        updatedAt = pushedAt,
        ownerAvatarUrl = owner.avatarUrl,
    ),
)

fun IssueInfo.toResult(matches: List<Match>) = ConversationResult(
    summary = SubjectSummary(
        repo = repository.repositoryName.id,
        number = number,
        title = title,
        state = when {
            state == IssueState.OPEN -> SubjectState.IssueOpen
            stateReason == IssueStateReason.NOT_PLANNED || stateReason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
            else -> SubjectState.IssueClosed
        },
        subtitle = "${author?.login ?: "ghost"} opened ${createdAt.relativeTime()}",
        labels = labels?.nodes.orEmpty().mapNotNull { label -> label?.let { LabelInfo(it.name, it.color) } },
        commentCount = comments.totalCount,
    ),
    isPull = false,
    match = matches.inBody(),
)

fun PullInfo.toResult(matches: List<Match>) = ConversationResult(
    summary = SubjectSummary(
        repo = repository.repositoryName.id,
        number = number,
        title = title,
        state = when (pullState) {
            PullRequestState.MERGED -> SubjectState.PullMerged
            PullRequestState.CLOSED -> SubjectState.PullClosed
            else -> if (isDraft) SubjectState.PullDraft else SubjectState.PullOpen
        },
        subtitle = "${author?.login ?: "ghost"} opened ${createdAt.relativeTime()}",
        labels = labels?.nodes.orEmpty().mapNotNull { label -> label?.let { LabelInfo(it.name, it.color) } },
        commentCount = comments.totalCount,
    ),
    isPull = true,
    match = matches.inBody(),
)

fun SearchDiscussionsQuery.OnDiscussion.toResult(matches: List<Match>) = DiscussionResult(
    repo = repository.repositoryName.id,
    number = number,
    title = title,
    subtitle = "${author?.login ?: "ghost"} started ${createdAt.relativeTime()} in ${category.name}",
    isAnswered = isAnswered == true,
    commentCount = comments.totalCount,
    match = matches.inBody(),
)

fun PersonInfo.toResult(): PersonResult? =
    onUser?.let { PersonResult(UserSummary(it.login, it.name, it.avatarUrl, it.bio), it.location) }
        ?: onOrganization?.let { PersonResult(UserSummary(it.login, it.name, it.avatarUrl, it.description, isOrganization = true), it.location) }

/** The title is on screen anyway, so only what was found below it needs to be shown. */
private fun List<Match>.inBody(): HighlightedText? = firstOrNull { it.property != "title" }?.let { match ->
    val text = match.fragment.map { if (it.isWhitespace()) ' ' else it }.joinToString("")
    HighlightedText(text, match.highlights.map { it.beginIndice until it.endIndice })
}
