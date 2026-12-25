package io.github.kuucheen.bettergithub.core.conversation

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.graphql.type.LockReason
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Changes the [SubjectMetadata] the view model holds. */
fun interface MetadataStore {
    fun change(change: (SubjectMetadata) -> SubjectMetadata)
}

/**
 * Carries out what people change in a [MetadataSection]: shows the result immediately, tells GitHub, and undoes it with
 * a message when that fails. View models create one with [metadataController]:
 *
 * ```
 * val metadata = metadataController(github, onSaved = timeline::loadNew) { change ->
 *     issue.update { it.copy(metadata = change(it.metadata)) }
 * }
 * ```
 */
class MetadataController(
    val actions: MetadataActions,
    private val comments: CommentActions,
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val onSaved: () -> Unit,
    private val store: MetadataStore,
) {
    private val saving = Mutex()

    fun setLabels(metadata: SubjectMetadata, labels: List<LabelUi>): Job =
        change({ it.copy(labels = labels) }, { it.copy(labels = metadata.labels) }) {
            actions.changeLabels(metadata.subject.id, metadata.labels, labels)
        }

    fun setAssignees(metadata: SubjectMetadata, assignees: List<ActorUi>): Job =
        change({ it.copy(assignees = assignees) }, { it.copy(assignees = metadata.assignees) }) {
            actions.changeAssignees(metadata.subject.id, metadata.assignees, assignees)
        }

    fun setMilestone(metadata: SubjectMetadata, milestone: MilestoneUi?): Job =
        change({ it.copy(milestone = milestone) }, { it.copy(milestone = metadata.milestone) }) {
            actions.setMilestone(metadata.subject, milestone)
        }

    fun setIssueType(metadata: SubjectMetadata, type: IssueTypeUi?): Job =
        change({ it.copy(issueType = type) }, { it.copy(issueType = metadata.issueType) }) {
            actions.setIssueType(metadata.subject.id, type)
        }

    /** Adds to and removes from projects. New cards appear once GitHub has created them, because only then their status is known. */
    fun setProjects(metadata: SubjectMetadata, projects: List<ProjectUi>): Job {
        val current = metadata.projects.orEmpty()
        val (added, removed) = changes(current.map { it.project.id }, projects.map { it.id })
        val removedItems = current.filter { it.project.id in removed }
        return change(
            { it.copy(projects = it.projects.orEmpty() - removedItems.toSet()) },
            { it.copy(projects = (it.projects.orEmpty() + removedItems).distinctBy(ProjectItemUi::id)) },
        ) {
            added.forEach { id ->
                val item = actions.addToProject(id, metadata.subject.id)
                store.change { it.copy(projects = it.projects.orEmpty() + item) }
            }
            removedItems.forEach { actions.removeFromProject(it) }
        }
    }

    fun setProjectStatus(item: ProjectItemUi, status: ProjectStatusUi?): Job =
        change({ it.withProject(item.copy(status = status)) }, { it.withProject(item) }) { actions.setProjectStatus(item, status) }

    /** [reviewers] are all people and teams whose review is wanted. Finished reviews stay. */
    fun setReviewRequests(metadata: SubjectMetadata, reviewers: List<ActorUi>): Job {
        val wanted = reviewers.map { it.id }
        val finished = metadata.reviewers.filter { it.state != null && it.actor.id !in wanted }
        val waiting = metadata.reviewers.filter { it.state == null }.associateBy { it.actor.id }
        val requested = reviewers.map { waiting[it.id] ?: ReviewerUi(it) }
        return change({ it.copy(reviewers = finished + requested) }, { it.copy(reviewers = metadata.reviewers) }) {
            actions.changeReviewRequests(metadata.subject, waiting.values.map { it.actor }, reviewers)
        }
    }

    /** Links pull requests to an issue, or issues to a pull request. */
    fun setLinked(metadata: SubjectMetadata, linked: List<LinkedSubject>): Job {
        val (added, removed) = changes(metadata.linked.map { it.id }, linked.map { it.id })
        val id = metadata.subject.id
        val isPull = metadata.subject.kind == SubjectKind.PullRequest
        val saved = metadata.linked.toMutableList()
        return change({ it.copy(linked = linked) }, { it.copy(linked = saved) }) {
            added.forEach { other ->
                if (isPull) actions.link(other, id) else actions.link(id, other)
                saved += linked.filter { it.id == other }
            }
            removed.forEach { other ->
                if (isPull) actions.unlink(other, id) else actions.unlink(id, other)
                saved.removeAll { it.id == other }
            }
        }
    }

    /** Throws `GitHubException`, so that the dialog can stay open. */
    suspend fun createBranch(metadata: SubjectMetadata, name: String, oid: String) {
        val branch = actions.createBranch(metadata.subject.id, name, oid)
        store.change { it.copy(branches = it.branches + branch) }
        onSaved()
    }

    fun unlinkBranch(metadata: SubjectMetadata, branch: LinkedBranchUi): Job =
        change({ it.copy(branches = it.branches - branch) }, { it.copy(branches = metadata.branches) }) { actions.unlinkBranch(branch) }

    fun setSubscribed(metadata: SubjectMetadata, subscribed: Boolean): Job =
        change({ it.copy(isSubscribed = subscribed) }, { it.copy(isSubscribed = !subscribed) }) {
            if (subscribed) comments.subscribe(metadata.subject.id) else comments.unsubscribe(metadata.subject.id)
        }

    fun lock(metadata: SubjectMetadata, reason: LockReason?): Job =
        change({ it.copy(isLocked = true, lockReason = reason) }, { it.copy(isLocked = false, lockReason = null) }) {
            comments.lock(metadata.subject.id, reason)
        }

    fun unlock(metadata: SubjectMetadata): Job =
        change({ it.copy(isLocked = false, lockReason = null) }, { it.copy(isLocked = true, lockReason = metadata.lockReason) }) {
            comments.unlock(metadata.subject.id)
        }

    private fun SubjectMetadata.withProject(item: ProjectItemUi) = copy(projects = projects?.map { if (it.id == item.id) item else it })

    /** Changes are sent one after another, so that quick successive ones arrive in the right order. */
    private fun change(
        apply: (SubjectMetadata) -> SubjectMetadata,
        undo: (SubjectMetadata) -> SubjectMetadata,
        save: suspend () -> Unit,
    ): Job {
        store.change(apply)
        return scope.launchChange(showMessage, undo = { store.change(undo) }) {
            saving.withLock { save() }
            onSaved()
        }
    }
}

/**
 * Creates the [MetadataController] of a screen. [store] applies changes to the metadata the view model holds.
 * [onSaved] is called after every change that reached GitHub, for loading the new timeline events.
 */
fun ScreenModel.metadataController(github: GitHubClient, onSaved: () -> Unit = {}, store: MetadataStore) =
    MetadataController(MetadataActions(github), CommentActions(github), viewModelScope, ::showMessage, onSaved, store)
