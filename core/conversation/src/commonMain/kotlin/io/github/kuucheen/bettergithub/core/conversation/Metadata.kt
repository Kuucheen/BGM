package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueMetadata
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ProjectFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.ProjectItemFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.PullMetadata
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.LockReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2SingleSelectFieldOptionColor
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState

/** What github.com shows in the sidebar of an issue or pull request. Get it with `issueMetadata.toUi()` or `pullMetadata.toUi()`. */
@Immutable
data class SubjectMetadata(
    val subject: SubjectRef,
    val permissions: SubjectPermissions,
    val assignees: List<ActorUi> = emptyList(),
    val labels: List<LabelUi> = emptyList(),
    val milestone: MilestoneUi? = null,
    /** Only issues of organizations have types. */
    val issueType: IssueTypeUi? = null,
    /** Null when the token may not read projects. */
    val projects: List<ProjectItemUi>? = null,
    /** Only for pull requests. */
    val reviewers: List<ReviewerUi> = emptyList(),
    /** For issues the pull requests that close them, for pull requests the issues they close. */
    val linked: List<LinkedSubject> = emptyList(),
    val branches: List<LinkedBranchUi> = emptyList(),
    val participants: List<ActorUi> = emptyList(),
    val participantCount: Int = participants.size,
    val isSubscribed: Boolean = false,
    val isLocked: Boolean = false,
    val lockReason: LockReason? = null,
)

/** What the viewer may change. */
@Immutable
data class SubjectPermissions(
    val canAssign: Boolean = false,
    val canLabel: Boolean = false,
    val canSetMilestone: Boolean = false,
    val canSetType: Boolean = false,
    val canRequestReviews: Boolean = false,
    val canEditProjects: Boolean = false,
    /** Linking pull requests and branches. */
    val canLink: Boolean = false,
    val canLock: Boolean = false,
    val canSubscribe: Boolean = false,
)

/** Somebody who reviewed or was asked to. [state] is null while the review is awaited. */
@Immutable
data class ReviewerUi(
    val actor: ActorUi,
    val state: PullRequestReviewState? = null,
    val isCodeOwner: Boolean = false,
    val reviewUrl: String? = null,
)

/** A branch created for an issue. */
@Immutable
data class LinkedBranchUi(val id: String, val repo: RepoId, val name: String)

@Immutable
data class ProjectUi(
    val id: String,
    val number: Int,
    val title: String,
    val url: String,
    val owner: String,
    val isOrgProject: Boolean,
    val isClosed: Boolean = false,
    val isPublic: Boolean = false,
    val canUpdate: Boolean = false,
)

/** One value of the Status field of a project. */
@Immutable
data class ProjectStatusUi(val id: String, val name: String, val color: ProjectV2SingleSelectFieldOptionColor)

/** The card of an issue or pull request on a project. [statusFieldId] is null when the project has no Status field. */
@Immutable
data class ProjectItemUi(
    val id: String,
    val project: ProjectUi,
    val status: ProjectStatusUi? = null,
    val statusFieldId: String? = null,
    val statusOptions: List<ProjectStatusUi> = emptyList(),
)

fun ProjectFields.toUi() = ProjectUi(
    id = id,
    number = number,
    title = title,
    url = url,
    owner = owner.onActor?.login.orEmpty(),
    isOrgProject = owner.__typename == "Organization",
    isClosed = closed,
    isPublic = public,
    canUpdate = viewerCanUpdate,
)

fun ProjectItemFields.toUi(): ProjectItemUi {
    val field = project.field?.onProjectV2SingleSelectField
    val value = fieldValueByName?.onProjectV2ItemFieldSingleSelectValue
    return ProjectItemUi(
        id = id,
        project = project.projectFields.toUi(),
        status = value?.optionId?.let { ProjectStatusUi(it, value.name.orEmpty(), value.color) },
        statusFieldId = field?.id,
        statusOptions = field?.options.orEmpty().map { ProjectStatusUi(it.id, it.name, it.color) },
    )
}

/** The fragment doesn't know where the issue is, so [repo] and [number] have to be given. */
fun IssueMetadata.toUi(repo: RepoId, number: Int): SubjectMetadata {
    val permission = repository.viewerPermission
    return SubjectMetadata(
        subject = SubjectRef(id, repo, number, SubjectKind.Issue),
        permissions = SubjectPermissions(
            canAssign = viewerCanAssign,
            canLabel = viewerCanLabel,
            canSetMilestone = viewerCanSetMilestone,
            canSetType = viewerCanType == true,
            canEditProjects = permission.canTriage && repository.hasProjectsEnabled,
            canLink = permission.canWrite,
            canLock = permission.canWrite,
            canSubscribe = viewerCanSubscribe,
        ),
        assignees = assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
        labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
        milestone = milestone?.milestoneFields?.toUi(),
        issueType = issueType?.issueTypeFields?.toUi(),
        projects = projectItems?.nodes?.mapNotNull { it?.projectItemFields?.toUi() },
        linked = closedByPullRequestsReferences?.nodes.orEmpty().mapNotNull { it?.pullReference?.toUi() },
        branches = linkedBranches.nodes.orEmpty().mapNotNull { branch ->
            branch?.ref?.let { LinkedBranchUi(branch.id, RepoId(it.repository.owner.login, it.repository.name), it.name) }
        },
        participants = participants.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
        participantCount = participants.totalCount,
        isSubscribed = viewerSubscription == SubscriptionState.SUBSCRIBED,
        isLocked = locked,
        lockReason = activeLockReason,
    )
}

/** The fragment doesn't know where the pull request is, so [repo] and [number] have to be given. */
fun PullMetadata.toUi(repo: RepoId, number: Int): SubjectMetadata {
    val permission = repository.viewerPermission
    return SubjectMetadata(
        subject = SubjectRef(id, repo, number, SubjectKind.PullRequest),
        permissions = SubjectPermissions(
            canAssign = viewerCanAssign,
            canLabel = viewerCanLabel,
            canSetMilestone = permission.canTriage,
            canRequestReviews = permission.canTriage,
            canEditProjects = permission.canTriage && repository.hasProjectsEnabled,
            canLink = permission.canWrite,
            canLock = permission.canWrite,
            canSubscribe = viewerCanSubscribe,
        ),
        assignees = assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
        labels = labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toUi() },
        milestone = milestone?.milestoneFields?.toUi(),
        projects = projectItems?.nodes?.mapNotNull { it?.projectItemFields?.toUi() },
        reviewers = reviewers(),
        linked = closingIssuesReferences?.nodes.orEmpty().mapNotNull { it?.issueReference?.toUi() },
        participants = participants.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() },
        participantCount = participants.totalCount,
        isSubscribed = viewerSubscription == SubscriptionState.SUBSCRIBED,
        isLocked = locked,
        lockReason = activeLockReason,
    )
}

/** Requested reviews come after finished ones. Somebody who is asked again counts as requested. */
private fun PullMetadata.reviewers(): List<ReviewerUi> {
    val requested = reviewRequests?.nodes.orEmpty().mapNotNull { request ->
        request?.requestedReviewer?.reviewerFields?.toUi()?.let { ReviewerUi(it, isCodeOwner = request.asCodeOwner) }
    }
    val reviewed = latestReviews?.nodes.orEmpty().mapNotNull { review ->
        review?.author?.actorFields?.toUi()?.let { ReviewerUi(it, review.state, reviewUrl = review.url) }
    }
    val waitingFor = requested.map { it.actor.login }
    return reviewed.filter { it.actor.login !in waitingFor && it.actor.login != author?.actorFields?.login } + requested
}

/** True for people who may label, assign and close. */
internal val RepositoryPermission?.canTriage: Boolean get() = this == RepositoryPermission.TRIAGE || canWrite

internal val RepositoryPermission?.canWrite: Boolean
    get() = this == RepositoryPermission.WRITE || this == RepositoryPermission.MAINTAIN || this == RepositoryPermission.ADMIN
