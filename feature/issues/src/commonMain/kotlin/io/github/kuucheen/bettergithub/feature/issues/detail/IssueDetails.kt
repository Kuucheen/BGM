package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.SubjectMetadata
import io.github.kuucheen.bettergithub.core.conversation.issueSubjectState
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueState
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.feature.issues.graphql.IssueDetailsQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.IssueRelations
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.RelatedIssue
import io.github.kuucheen.bettergithub.feature.issues.list.SubIssueProgress

/** Everything on the page of an issue. */
@Immutable
data class IssueDetails(
    val subject: LinkedSubject,
    val repositoryId: String,
    val body: CommentUi,
    val metadata: SubjectMetadata,
    val relations: IssueRelationships,
    val timeline: IssueTimeline,
    val isPinned: Boolean,
    val permissions: DetailPermissions,
    /** Why the viewer can't comment, or null if they can. */
    val lockedText: String?,
) {
    val isOpen: Boolean get() = subject.state == SubjectState.IssueOpen
}

/** What the viewer may do, apart from the changes in the sidebar. */
@Immutable
data class DetailPermissions(
    val canClose: Boolean,
    val canReopen: Boolean,
    val canEdit: Boolean,
    val canDelete: Boolean,
    /** Sub-issues, parents and dependencies. */
    val canRelate: Boolean,
    /** Creating sub-issues in the same repository. */
    val canCreate: Boolean,
    /** Pinning, transferring and converting to a discussion. */
    val canMaintain: Boolean,
    val canConvert: Boolean,
)

/** Another issue with the progress of the issues below it. */
@Immutable
data class RelatedIssueUi(val subject: LinkedSubject, val progress: SubIssueProgress) {
    val id: String get() = subject.id
}

@Immutable
data class IssueRelationships(
    val parent: RelatedIssueUi? = null,
    val duplicateOf: LinkedSubject? = null,
    val subIssues: List<RelatedIssueUi> = emptyList(),
    val blockedBy: List<RelatedIssueUi> = emptyList(),
    val blocking: List<RelatedIssueUi> = emptyList(),
) {
    val hasDependencies: Boolean get() = blockedBy.isNotEmpty() || blocking.isNotEmpty()

    /** How many sub-issues are closed, for whatever reason. */
    val progress: SubIssueProgress get() = SubIssueProgress(subIssues.count { it.subject.state != SubjectState.IssueOpen }, subIssues.size)
}

internal fun RelatedIssue.toUi() =
    RelatedIssueUi(issueReference.toUi(), SubIssueProgress(subIssuesSummary.completed, subIssuesSummary.total))

/** Null when [number] doesn't belong to an issue but to a pull request. */
internal fun IssueDetailsQuery.Repository.toDetails(number: Int): IssueDetails? {
    val issue = issueOrPullRequest?.onIssue ?: return null
    val repo = RepoId(owner.login, name)
    val canWrite = !isArchived && viewerPermission in WRITERS
    val metadata = issue.issueMetadata.toUi(repo, number)
    return IssueDetails(
        subject = LinkedSubject(
            issue.id, repo, number, issue.title, issue.url, issueSubjectState(issue.state, issue.stateReason), isPullRequest = false,
        ),
        repositoryId = id,
        body = issue.commentFields.toUi(),
        metadata = metadata,
        relations = issue.issueRelations.toUi(),
        timeline = IssueTimeline.of(issue.head.timelinePage.toPart(number), issue.tail.timelinePage.toPart(number, fromEnd = true)),
        isPinned = issue.isPinned == true,
        permissions = DetailPermissions(
            canClose = issue.state == IssueState.OPEN && issue.viewerCanClose,
            canReopen = issue.state == IssueState.CLOSED && issue.viewerCanReopen,
            canEdit = issue.viewerCanUpdate,
            canDelete = issue.viewerCanDelete,
            canRelate = canWrite || (!isArchived && viewerPermission == RepositoryPermission.TRIAGE),
            canCreate = viewerCanCreateIssues,
            canMaintain = canWrite,
            canConvert = canWrite && hasDiscussionsEnabled,
        ),
        lockedText = when {
            isArchived -> "This repository is archived, so nobody can comment."
            metadata.isLocked && !canWrite -> "This conversation has been locked and limited to collaborators."
            else -> null
        },
    )
}

private fun IssueRelations.toUi() = IssueRelationships(
    parent = parent?.relatedIssue?.toUi(),
    duplicateOf = duplicateOf?.issueReference?.toUi(),
    subIssues = subIssues.nodes.orEmpty().mapNotNull { it?.relatedIssue?.toUi() },
    blockedBy = blockedBy.nodes.orEmpty().mapNotNull { it?.relatedIssue?.toUi() },
    blocking = blocking.nodes.orEmpty().mapNotNull { it?.relatedIssue?.toUi() },
)

internal val WRITERS = setOf(RepositoryPermission.WRITE, RepositoryPermission.MAINTAIN, RepositoryPermission.ADMIN)
