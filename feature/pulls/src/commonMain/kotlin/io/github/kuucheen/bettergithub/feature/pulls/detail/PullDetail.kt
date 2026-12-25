package io.github.kuucheen.bettergithub.feature.pulls.detail

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.SubjectMetadata
import io.github.kuucheen.bettergithub.core.conversation.pullSubjectState
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullDetailQuery
import io.github.kuucheen.bettergithub.feature.pulls.review.PullHead
import kotlin.time.Instant

/** A pull request without its timeline, reviews and checks, which are loaded separately. */
@Immutable
data class PullDetail(
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    /** The description, which can be edited and reacted to like a comment. */
    val body: CommentUi,
    val metadata: SubjectMetadata,
    val baseBranch: String,
    val head: PullHead,
    val commits: Int,
    val changedFiles: Int,
    val additions: Int,
    val deletions: Int,
    val mergedBy: ActorUi?,
    val mergedAt: Instant?,
    /** All pull requests of the stack it belongs to, the lowest first. */
    val stack: List<LinkedSubject>,
    val isAuthor: Boolean,
    val canUpdate: Boolean,
    val canCommitSuggestions: Boolean,
    /** Whether people who can merge may push to the branch in the author's fork. Null when it isn't in a fork. */
    val maintainersCanPush: Boolean?,
    /** The commit the user reviewed last, if something was pushed since then. */
    val lastReviewedSha: String?,
) {
    val id: String get() = metadata.subject.id

    /** The name of the branch, with its owner if it is in a fork: `octocat:patch-1`. */
    val headLabel: String
        get() = when {
            head.repo == null -> "unknown repository"
            head.repo == repo -> head.branch
            else -> "${head.repo.owner}:${head.branch}"
        }
}

fun PullDetailQuery.Data.toDetail(repo: RepoId, number: Int): PullDetail {
    val pull = repository?.pullRequest ?: throw GitHubException.NotFound()
    val head = PullHead(pull.headRepository?.let { RepoId(it.owner.login, it.name) }, pull.headRefName, pull.headRefOid)
    return PullDetail(
        repo = repo,
        number = number,
        title = pull.title,
        state = pullSubjectState(pull.state, pull.isDraft, pull.isInMergeQueue),
        body = pull.commentFields.toUi(),
        metadata = pull.pullMetadata.toUi(repo, number),
        baseBranch = pull.baseRefName,
        head = head,
        commits = pull.commits.totalCount,
        changedFiles = pull.changedFiles,
        additions = pull.additions,
        deletions = pull.deletions,
        mergedBy = pull.mergedBy?.actorFields?.toUi(),
        mergedAt = pull.mergedAt,
        stack = pull.stack?.entries?.nodes.orEmpty().filterNotNull().sortedBy { it.position }
            .mapNotNull { it.pullRequest?.pullReference?.toUi() },
        isAuthor = pull.viewerDidAuthor,
        canUpdate = pull.viewerCanUpdate,
        canCommitSuggestions = pull.viewerCanApplySuggestion,
        maintainersCanPush = pull.maintainerCanModify.takeIf { pull.isCrossRepository },
        lastReviewedSha = pull.viewerLatestReview?.takeIf { it.state != PullRequestReviewState.PENDING }?.commit?.oid
            ?.takeIf { it != head.sha },
    )
}
