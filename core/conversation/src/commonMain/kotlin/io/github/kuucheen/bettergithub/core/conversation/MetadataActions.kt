package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.conversation.graphql.AddAssigneesMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.AddLabelsMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.AddToProjectMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.ClearProjectStatusMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.CreateLabelMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.CreateLinkedBranchMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.DeleteLinkedBranchMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.LinkPullsMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.RemoveAssigneesMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.RemoveFromProjectMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.RemoveLabelsMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SetIssueMilestoneMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SetIssueTypeMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SetProjectStatusMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SetPullMilestoneMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.SetReviewRequestsMutation
import io.github.kuucheen.bettergithub.core.conversation.graphql.UnlinkPullsMutation
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException

/**
 * Changes labels, assignees and everything else in the sidebar of an issue, pull request or discussion.
 * Ids are GraphQL node ids. All functions throw `GitHubException`.
 *
 * To also update the screen use [MetadataController], which calls this class.
 */
class MetadataActions(private val github: GitHubClient) {
    /** Also works for discussions. */
    suspend fun changeLabels(subjectId: String, from: List<LabelUi>, to: List<LabelUi>) {
        val (added, removed) = changes(from.map { it.id }, to.map { it.id })
        if (added.isNotEmpty()) github.mutate(AddLabelsMutation(subjectId, added))
        if (removed.isNotEmpty()) github.mutate(RemoveLabelsMutation(subjectId, removed))
    }

    /** [color] has the form `d73a4a`. */
    suspend fun createLabel(repositoryId: String, name: String, color: String, description: String?): LabelUi =
        github.mutate(CreateLabelMutation(repositoryId, name, color, description)).createLabel?.label?.labelFields?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't return the new label.")

    suspend fun changeAssignees(subjectId: String, from: List<ActorUi>, to: List<ActorUi>) {
        val (added, removed) = changes(from.map { it.id }, to.map { it.id })
        if (added.isNotEmpty()) github.mutate(AddAssigneesMutation(subjectId, added))
        if (removed.isNotEmpty()) github.mutate(RemoveAssigneesMutation(subjectId, removed))
    }

    /** Null removes the milestone. */
    suspend fun setMilestone(subject: SubjectRef, milestone: MilestoneUi?) {
        when (subject.kind) {
            SubjectKind.Issue -> github.mutate(SetIssueMilestoneMutation(subject.id, milestone?.id))
            SubjectKind.PullRequest -> github.mutate(SetPullMilestoneMutation(subject.id, milestone?.id))
            SubjectKind.Discussion -> throw GitHubException.Validation("Discussions have no milestones.")
        }
    }

    /** Null removes the type. */
    suspend fun setIssueType(issueId: String, type: IssueTypeUi?) {
        github.mutate(SetIssueTypeMutation(issueId, type?.id))
    }

    suspend fun addToProject(projectId: String, subjectId: String): ProjectItemUi =
        github.mutate(AddToProjectMutation(projectId, subjectId)).addProjectV2ItemById?.item?.projectItemFields?.toUi()
            ?: throw GitHubException.Unexpected("GitHub didn't return the new project item.")

    suspend fun removeFromProject(item: ProjectItemUi) {
        github.mutate(RemoveFromProjectMutation(item.project.id, item.id))
    }

    /** Moves the card to another column. Null removes the status. */
    suspend fun setProjectStatus(item: ProjectItemUi, status: ProjectStatusUi?) {
        val field = item.statusFieldId ?: throw GitHubException.Validation("This project has no Status field.")
        if (status == null) {
            github.mutate(ClearProjectStatusMutation(item.project.id, item.id, field))
        } else {
            github.mutate(SetProjectStatusMutation(item.project.id, item.id, field, status.id))
        }
    }

    /** Requests reviews from exactly these people, bots and teams, and withdraws all other open requests. */
    suspend fun setReviewRequests(pullId: String, reviewers: List<ActorUi>) {
        fun ids(vararg kinds: ActorKind) = reviewers.filter { it.kind in kinds }.map { it.id }
        github.mutate(SetReviewRequestsMutation(pullId, ids(ActorKind.User, ActorKind.Mannequin), ids(ActorKind.Bot), ids(ActorKind.Team)))
    }

    /** Makes the pull request close the issue when it is merged. */
    suspend fun link(issueId: String, pullId: String) {
        github.mutate(LinkPullsMutation(issueId, listOf(pullId)))
    }

    suspend fun unlink(issueId: String, pullId: String) {
        github.mutate(UnlinkPullsMutation(issueId, listOf(pullId)))
    }

    /** Creates a branch for an issue, starting at the commit [oid]. */
    suspend fun createBranch(issueId: String, name: String, oid: String): LinkedBranchUi {
        val branch = github.mutate(CreateLinkedBranchMutation(issueId, oid, name)).createLinkedBranch?.linkedBranch
        val ref = branch?.ref ?: throw GitHubException.Validation("The branch couldn't be created. Its name may already be taken.")
        return LinkedBranchUi(branch.id, RepoId(ref.repository.owner.login, ref.repository.name), ref.name)
    }

    /** Removes the link to the branch, not the branch itself. */
    suspend fun unlinkBranch(branch: LinkedBranchUi) {
        github.mutate(DeleteLinkedBranchMutation(branch.id))
    }
}

/** What to add and what to remove to get [from] one list [to] the other. */
internal fun <T> changes(from: List<T>, to: List<T>): Pair<List<T>, List<T>> = (to - from.toSet()) to (from - to.toSet())
