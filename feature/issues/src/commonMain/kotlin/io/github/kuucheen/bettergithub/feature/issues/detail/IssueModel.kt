package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.CommentController
import io.github.kuucheen.bettergithub.core.conversation.ComposerState
import io.github.kuucheen.bettergithub.core.conversation.ISSUE_TIMELINE_TYPES
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject
import io.github.kuucheen.bettergithub.core.conversation.MetadataController
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.conversation.cachedQueryWithProjects
import io.github.kuucheen.bettergithub.core.conversation.changeComment
import io.github.kuucheen.bettergithub.core.conversation.commentController
import io.github.kuucheen.bettergithub.core.conversation.composerState
import io.github.kuucheen.bettergithub.core.conversation.metadataController
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.IssueDetailsQuery
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Which issue to show. [commentId] is the number of a comment to scroll to. */
data class IssueStart(val repo: RepoId, val number: Int, val commentId: Long? = null)

class IssueModel(private val start: IssueStart, private val github: GitHubClient, drafts: DraftStore) : ScreenModel() {
    private val api = IssueApi(github)

    private val _isPullRequest = MutableStateFlow(false)

    /** Issues and pull requests share their numbers, so a link may lead to the wrong screen. */
    val isPullRequest: StateFlow<Boolean> = _isPullRequest.asStateFlow()

    private val _linkedEntry = MutableStateFlow<String?>(null)

    /** Id of the comment the user came for, once it is loaded. */
    val linkedEntry: StateFlow<String?> = _linkedEntry.asStateFlow()

    val issue: Loader<IssueDetails> = loader {
        github.cachedQueryWithProjects { withProjects ->
            IssueDetailsQuery(start.repo.owner, start.repo.name, start.number, ISSUE_TIMELINE_TYPES, withProjects)
        }.map { cached ->
            val repository = cached.value.repository ?: throw GitHubException.NotFound()
            _isPullRequest.value = repository.issueOrPullRequest?.onPullRequest != null
            Cached(repository.toDetails(start.number) ?: throw GitHubException.NotFound(), cached.isFresh)
        }
    }

    val composer: ComposerState = composerState(drafts, "${start.repo}#${start.number}")

    val comments: CommentController = commentController(github) { id, change ->
        issue.update {
            it.copy(body = if (it.body.id == id) change(it.body) ?: it.body else it.body, timeline = it.timeline.changeComment(id, change))
        }
    }

    val metadata: MetadataController = metadataController(github, onSaved = ::loadNew) { change ->
        issue.update { it.copy(metadata = change(it.metadata)) }
    }

    val relations = RelationsController(api, ::changeIssue)

    private val current: IssueDetails get() = issue.state.value.valueOrNull ?: throw GitHubException.NotFound()

    /** Fills the gap after [cursor] in a long timeline. */
    fun loadMore(cursor: String?) {
        action("more-$cursor") { addToTimeline(api.timeline(current.subject, after = cursor).first) }
    }

    /** Loads the events that were added since, for example by a change the viewer just made. */
    private fun loadNew() {
        viewModelScope.launch {
            try {
                do {
                    val cursor = current.timeline.endCursor
                    val (part, hasMore) = api.timeline(current.subject, after = cursor)
                    issue.update { it.copy(timeline = it.timeline.withNew(part, after = cursor)) }
                } while (hasMore && part.endCursor != cursor)
            } catch (_: GitHubException) {
                // What the user did has worked. The events will be there after the next refresh.
            }
        }
    }

    /** Loads the comment a link points to if it isn't there yet. */
    fun showLinkedComment() {
        val commentId = start.commentId ?: return
        if (_linkedEntry.value != null) return
        val find = { current.timeline.entries.firstOrNull { it is TimelineEntry.Comment && it.comment.databaseId == commentId } }
        action("link") {
            if (find() == null) addToTimeline(api.timelineSince(current.subject, commentId))
            _linkedEntry.value = find()?.id
        }
    }

    private fun addToTimeline(part: TimelinePart) = issue.update { it.copy(timeline = it.timeline + part) }

    /** Throws `GitHubException`, like all other functions the comment box calls. */
    suspend fun comment(text: String) {
        val comment = comments.actions.add(current.subject.id, text)
        issue.update { it.copy(timeline = it.timeline.withOwn(TimelineEntry.Comment(comment))) }
        loadNew()
    }

    suspend fun close(text: String, reason: IssueClosedStateReason, duplicateOf: LinkedSubject? = null) {
        commentFirst(text)
        api.close(current.subject.id, reason, duplicateOf?.id)
        val state = if (reason == IssueClosedStateReason.COMPLETED) SubjectState.IssueClosed else SubjectState.IssueNotPlanned
        setState(state, duplicateOf)
    }

    suspend fun reopen(text: String) {
        commentFirst(text)
        api.reopen(current.subject.id)
        setState(SubjectState.IssueOpen, duplicateOf = null)
    }

    /** Empties the comment box right away, so that trying again after an error doesn't post the comment twice. */
    private suspend fun commentFirst(text: String) {
        if (text.isBlank()) return
        comment(text)
        composer.discard()
    }

    private fun setState(state: SubjectState, duplicateOf: LinkedSubject?) {
        issue.update {
            val isOpen = state == SubjectState.IssueOpen
            it.copy(
                subject = it.subject.copy(state = state),
                permissions = it.permissions.copy(canClose = isOpen, canReopen = !isOpen),
                relations = it.relations.copy(duplicateOf = duplicateOf),
            )
        }
        loadNew()
    }

    /** For the menu, where nothing has been written. */
    fun closeNow(reason: IssueClosedStateReason, duplicateOf: LinkedSubject? = null) {
        action("state") { close("", reason, duplicateOf) }
    }

    fun reopenNow() {
        action("state") { reopen("") }
    }

    suspend fun editTitle(title: String) {
        api.editTitle(current.subject.id, title)
        issue.update { it.copy(subject = it.subject.copy(title = title)) }
        loadNew()
    }

    fun setPinned(pinned: Boolean) {
        val id = current.subject.id
        changeIssue({ it.copy(isPinned = pinned) }, { it.copy(isPinned = !pinned) }) { api.setPinned(id, pinned) }
    }

    fun delete(onDone: () -> Unit) {
        action("delete") {
            api.delete(current.subject.id)
            if (viewModelScope.isActive) onDone()
        }
    }

    /** Moves the issue to another repository, where it gets a new number. */
    suspend fun transfer(repositoryId: String, createLabels: Boolean): LinkedSubject =
        api.transfer(current.subject.id, repositoryId, createLabels)

    suspend fun createSubIssue(title: String, body: String) = withContext(NonCancellable) {
        val child = api.createSubIssue(current.repositoryId, current.subject.id, title, body)
        issue.update { it.copy(relations = it.relations.copy(subIssues = it.relations.subIssues + child)) }
        loadNew()
    }

    private fun changeIssue(apply: (IssueDetails) -> IssueDetails, undo: (IssueDetails) -> IssueDetails, save: suspend () -> Unit) {
        issue.update(apply)
        action("change", onError = { issue.update(undo) }) {
            save()
            loadNew()
        }
    }
}
