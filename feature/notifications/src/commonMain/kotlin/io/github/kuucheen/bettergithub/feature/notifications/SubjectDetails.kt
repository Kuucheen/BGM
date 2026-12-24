package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.feature.notifications.graphql.DiscussionSubjectQuery
import io.github.kuucheen.bettergithub.feature.notifications.graphql.SubjectsQuery
import io.github.kuucheen.bettergithub.feature.notifications.graphql.fragment.ActorInfo
import io.github.kuucheen.bettergithub.feature.notifications.graphql.fragment.Subject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** What the REST API leaves out about a notification: the state of its subject and what happened last. */
data class SubjectDetails(val state: ThreadState?, val activity: Activity?)

/** The state that decides about the icon of a notification. */
sealed interface ThreadState {
    data class IssueOrPull(val state: SubjectState) : ThreadState

    enum class Discussion : ThreadState { Open, Answered, Closed, Outdated, Duplicate }
}

/** The last thing somebody did, for example "merged this" or "commented" with the [text] of the comment. */
data class Activity(val login: String, val avatarUrl: String?, val action: String, val text: String? = null) {
    /** Everything but the name: `merged this`, `: Looks good to me`, or `approved this: Looks good to me`. */
    val summary: String
        get() = when {
            text == null -> " $action"
            action == COMMENTED -> ": $text"
            else -> " $action: $text"
        }

    companion object {
        const val COMMENTED = "commented"
    }
}

/** Loads the details of [threads] by thread id, in as few requests as possible. What can't be loaded is left out. */
fun GitHubClient.subjectDetails(threads: List<NotificationThread>): Flow<Map<String, SubjectDetails>> {
    val (discussions, others) = threads.filter { it.number != null }.partition { it.type == SubjectType.Discussion }
    val sources = others.chunked(SUBJECTS_PER_QUERY).map { chunk ->
        cachedQuery(subjectsQuery(chunk)).map { cached ->
            chunk.zip(cached.value.subjects()).mapNotNull { (thread, subject) -> subject?.let { thread.id to it.toDetails() } }.toMap()
        }
    } + discussions.map { thread ->
        cachedQuery(DiscussionSubjectQuery(thread.repo.owner, thread.repo.name, thread.number!!)).map { cached ->
            cached.value.repository?.discussion?.let { mapOf(thread.id to it.toDetails()) }.orEmpty()
        }
    }
    return sources.map { source ->
        // The list is complete without the details, so problems with them are not worth a message.
        source.catch { if (it !is GitHubException) throw it }
    }.merge()
}

private const val SUBJECTS_PER_QUERY = 10

private fun subjectsQuery(threads: List<NotificationThread>): SubjectsQuery {
    val slots = List(SUBJECTS_PER_QUERY) { threads.getOrElse(it) { threads.last() } }
    fun owner(index: Int) = slots[index].repo.owner
    fun name(index: Int) = slots[index].repo.name
    fun number(index: Int) = slots[index].number!!
    return SubjectsQuery(
        owner(0), name(0), number(0),
        owner(1), name(1), number(1),
        owner(2), name(2), number(2),
        owner(3), name(3), number(3),
        owner(4), name(4), number(4),
        owner(5), name(5), number(5),
        owner(6), name(6), number(6),
        owner(7), name(7), number(7),
        owner(8), name(8), number(8),
        owner(9), name(9), number(9),
    )
}

private fun SubjectsQuery.Data.subjects(): List<Subject?> = listOf(
    subject0?.issueOrPullRequest?.subject,
    subject1?.issueOrPullRequest?.subject,
    subject2?.issueOrPullRequest?.subject,
    subject3?.issueOrPullRequest?.subject,
    subject4?.issueOrPullRequest?.subject,
    subject5?.issueOrPullRequest?.subject,
    subject6?.issueOrPullRequest?.subject,
    subject7?.issueOrPullRequest?.subject,
    subject8?.issueOrPullRequest?.subject,
    subject9?.issueOrPullRequest?.subject,
)

private fun Subject.toDetails(): SubjectDetails {
    onIssue?.let { issue ->
        val state = when {
            issue.state == IssueState.OPEN -> SubjectState.IssueOpen
            issue.stateReason == IssueStateReason.NOT_PLANNED || issue.stateReason == IssueStateReason.DUPLICATE -> SubjectState.IssueNotPlanned
            else -> SubjectState.IssueClosed
        }
        return SubjectDetails(
            ThreadState.IssueOrPull(state),
            issue.issueEvents.nodes?.lastOrNull()?.toActivity() ?: issue.author?.actorInfo.did("opened this"),
        )
    }
    val pull = onPullRequest ?: return SubjectDetails(null, null)
    val state = when {
        pull.pullState == PullRequestState.MERGED -> SubjectState.PullMerged
        pull.pullState == PullRequestState.CLOSED -> SubjectState.PullClosed
        pull.isInMergeQueue -> SubjectState.PullQueued
        pull.isDraft -> SubjectState.PullDraft
        else -> SubjectState.PullOpen
    }
    return SubjectDetails(
        ThreadState.IssueOrPull(state),
        pull.pullEvents.nodes?.lastOrNull()?.toActivity(isMerged = state == SubjectState.PullMerged) ?: pull.author?.actorInfo.did("opened this"),
    )
}

private fun Subject.Node.toActivity(): Activity? =
    commentEvent?.let { it.author?.actorInfo.did(Activity.COMMENTED, it.bodyText) }
        ?: closedEvent?.let { it.actor?.actorInfo.did("closed this") }
        ?: reopenedEvent?.let { it.actor?.actorInfo.did("reopened this") }
        ?: assignedEvent?.let { it.actor?.actorInfo.assigned(it.assignee?.onActor?.login) }

private fun Subject.Node1.toActivity(isMerged: Boolean): Activity? =
    commentEvent?.let { it.author?.actorInfo.did(Activity.COMMENTED, it.bodyText) }
        // Merging also closes, so the last event of a merged pull request is that it was closed.
        ?: closedEvent?.let { it.actor?.actorInfo.did(if (isMerged) "merged this" else "closed this") }
        ?: reopenedEvent?.let { it.actor?.actorInfo.did("reopened this") }
        ?: assignedEvent?.let { it.actor?.actorInfo.assigned(it.assignee?.onActor?.login) }
        ?: onMergedEvent?.let { it.actor?.actorInfo.did("merged this") }
        ?: onReviewRequestedEvent?.let { it.actor?.actorInfo.did("requested a review") }
        ?: onReadyForReviewEvent?.let { it.actor?.actorInfo.did("marked this as ready for review") }
        ?: onPullRequestReview?.let { review ->
            val action = when (review.reviewState) {
                PullRequestReviewState.APPROVED -> "approved this"
                PullRequestReviewState.CHANGES_REQUESTED -> "requested changes"
                else -> "reviewed this"
            }
            review.author?.actorInfo.did(action, review.bodyText)
        }
        ?: onPullRequestCommit?.commit?.let { commit ->
            Activity(commit.author?.user?.login ?: commit.author?.name ?: return null, commit.author?.avatarUrl, "pushed a commit", commit.messageHeadline)
        }

private fun DiscussionSubjectQuery.Discussion.toDetails(): SubjectDetails {
    val state = when {
        stateReason == DiscussionStateReason.OUTDATED -> ThreadState.Discussion.Outdated
        stateReason == DiscussionStateReason.DUPLICATE -> ThreadState.Discussion.Duplicate
        closed -> ThreadState.Discussion.Closed
        isAnswered == true -> ThreadState.Discussion.Answered
        else -> ThreadState.Discussion.Open
    }
    val comment = comments.nodes?.lastOrNull()
    val reply = comment?.replies?.nodes?.lastOrNull()
    val activity = when {
        reply != null -> reply.author?.actorInfo.did(Activity.COMMENTED, reply.bodyText)
        comment != null -> comment.author?.actorInfo.did(Activity.COMMENTED, comment.bodyText)
        else -> author?.actorInfo.did("started this")
    }
    return SubjectDetails(state, activity)
}

/** Authors are missing when their account was deleted, which GitHub shows as "ghost". */
private fun ActorInfo?.did(action: String, text: String? = null) =
    Activity(this?.login ?: "ghost", this?.avatarUrl, action, text?.replace(whitespace, " ")?.trim()?.take(MAX_TEXT)?.ifEmpty { null })

private fun ActorInfo?.assigned(assignee: String?) =
    did(if (assignee == null || assignee == this?.login) "self-assigned this" else "assigned $assignee")

private val whitespace = Regex("""\s+""")
private const val MAX_TEXT = 300
