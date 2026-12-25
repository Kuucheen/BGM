package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.runtime.Immutable
import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.conversation.ISSUE_TIMELINE_TYPES
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.queryWithProjects
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateIssueInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.issues.graphql.AddBlockedByMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.AddSubIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.CloseIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.CreateIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.DeleteIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.FindIssueQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.FindIssuesQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.FindRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.IssueTimelineQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.MoveSubIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.PinIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.RemoveBlockedByMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.RemoveSubIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.ReopenIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.TransferIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.UnpinIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.UpdateIssueTitleMutation
import io.github.kuucheen.bettergithub.feature.issues.list.SubIssueProgress
import kotlin.time.Instant
import kotlinx.serialization.Serializable

@Serializable
private data class CommentLocation(val createdAt: Instant)

/** The requests behind the page of an issue. All functions throw `GitHubException`. */
internal class IssueApi(private val github: GitHubClient) {
    /** Events after a cursor, and whether there are more of them. */
    suspend fun timeline(issue: LinkedSubject, after: String?): Pair<TimelinePart, Boolean> = timeline(issue, after, since = null)

    /** Events starting with the comment [commentId], the number at the end of links to it. */
    suspend fun timelineSince(issue: LinkedSubject, commentId: Long): TimelinePart {
        val comment = github.get<CommentLocation>("/repos/${issue.repo}/issues/comments/$commentId")
        return timeline(issue, after = null, since = comment.createdAt).first
    }

    private suspend fun timeline(issue: LinkedSubject, after: String?, since: Instant?): Pair<TimelinePart, Boolean> {
        val data = github.queryWithProjects { withProjects ->
            IssueTimelineQuery(issue.id, ISSUE_TIMELINE_TYPES, after, since, withProjects)
        }
        val page = data.node?.onIssue?.timelineItems?.timelinePage ?: throw GitHubException.NotFound()
        return page.toPart(issue.number) to page.pageInfo.hasNextPage
    }

    suspend fun close(id: String, reason: IssueClosedStateReason, duplicateOf: String?) {
        github.mutate(CloseIssueMutation(id, reason, duplicateOf))
    }

    suspend fun reopen(id: String) {
        github.mutate(ReopenIssueMutation(id))
    }

    suspend fun editTitle(id: String, title: String) {
        github.mutate(UpdateIssueTitleMutation(id, title))
    }

    suspend fun setPinned(id: String, pinned: Boolean) {
        if (pinned) github.mutate(PinIssueMutation(id)) else github.mutate(UnpinIssueMutation(id))
    }

    suspend fun delete(id: String) {
        github.mutate(DeleteIssueMutation(id))
    }

    suspend fun transfer(id: String, repositoryId: String, createLabels: Boolean): LinkedSubject =
        github.mutate(TransferIssueMutation(id, repositoryId, createLabels)).transferIssue?.issue?.issueReference?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't say where the issue is now.")

    suspend fun createSubIssue(repositoryId: String, parentId: String, title: String, body: String): RelatedIssueUi {
        val input = CreateIssueInput(
            repositoryId = repositoryId,
            title = title,
            body = Optional.present(body),
            parentIssueId = Optional.present(parentId),
        )
        val issue = github.mutate(CreateIssueMutation(input)).createIssue?.issue
            ?: throw GitHubException.Unexpected("GitHub didn't return the new issue.")
        return RelatedIssueUi(issue.issueReference.toUi(), SubIssueProgress(0, 0))
    }

    suspend fun addSubIssue(parentId: String, childId: String) {
        github.mutate(AddSubIssueMutation(parentId, childId))
    }

    suspend fun removeSubIssue(parentId: String, childId: String) {
        github.mutate(RemoveSubIssueMutation(parentId, childId))
    }

    /** Puts a sub-issue right after another one, or before the first one when [afterId] is null. */
    suspend fun moveSubIssue(parentId: String, childId: String, afterId: String?, beforeId: String?) {
        val before = beforeId.takeIf { afterId == null }
        github.mutate(MoveSubIssueMutation(parentId, childId, afterId, before))
    }

    suspend fun addBlockedBy(blockedId: String, blockingId: String) {
        github.mutate(AddBlockedByMutation(blockedId, blockingId))
    }

    suspend fun removeBlockedBy(blockedId: String, blockingId: String) {
        github.mutate(RemoveBlockedByMutation(blockedId, blockingId))
    }

    /** Issues that match [text], which can also be a link, `#12` or `owner/name#12`. */
    suspend fun find(repo: RepoId, text: String): List<RelatedIssueUi> {
        val exact = parseIssueReference(text, repo)?.let { (where, number) ->
            github.query(FindIssueQuery(where.owner, where.name, number)).repository?.issue?.relatedIssue?.toUi()
        }
        if (exact != null) return listOf(exact)
        val place = if (PLACE.containsMatchIn(text)) "" else "repo:$repo "
        val state = if (text.isBlank()) "state:open " else ""
        return github.query(FindIssuesQuery("is:issue $place${state}sort:updated-desc $text".trim())).search.nodes.orEmpty()
            .mapNotNull { it?.relatedIssue?.toUi() }
    }

    /** Where issues of [owner] can be moved to. */
    suspend fun repositoriesOf(owner: String, text: String): List<TransferTarget> =
        github.query(FindRepositoriesQuery("user:$owner archived:false fork:true sort:updated-desc $text".trim())).search.nodes.orEmpty()
            .mapNotNull { it?.onRepository }
            .filter { it.hasIssuesEnabled && it.viewerPermission != null && it.viewerPermission != RepositoryPermission.READ }
            .map { TransferTarget(it.id, RepoId(it.owner.login, it.name), it.isPrivate) }

    private companion object {
        /** Searches in one repository unless the user says otherwise. */
        val PLACE = Regex("""(^|\s)(repo|org|user):""")
    }
}

/** A repository an issue can be moved to. */
@Immutable
data class TransferTarget(val id: String, val repo: RepoId, val isPrivate: Boolean)

/** Understands `#12`, `12`, `owner/name#12` and links to issues. */
internal fun parseIssueReference(text: String, repo: RepoId): Pair<RepoId, Int>? {
    val reference = text.trim()
    if (reference.startsWith("http")) return (GitHubLinks.parse(reference) as? Route.Issue)?.let { it.repo to it.number }
    val number = reference.substringAfter('#').toIntOrNull() ?: return null
    val place = reference.substringBefore('#', missingDelimiterValue = "")
    return if (place.isEmpty()) repo to number else RepoId.parse(place)?.let { it to number }
}
