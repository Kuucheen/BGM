package io.github.kuucheen.bettergithub.core.conversation

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReportedContentClassifiers
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.toggled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Changes the comment with [id] wherever the screen keeps it. A [change] that returns null removes it. */
fun interface CommentStore {
    fun change(id: String, change: (CommentUi) -> CommentUi?)
}

/**
 * Carries out what people do with a [CommentCard]: shows the result immediately, tells GitHub, and undoes it with a
 * message when that fails. View models create one with [commentController]:
 *
 * ```
 * val comments = commentController(github) { id, change ->
 *     issue.update { it.copy(body = it.body.changed(id, change) ?: it.body) }
 *     timeline.update { it.changeComment(id, change) }
 * }
 * ```
 */
class CommentController(
    val actions: CommentActions,
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val store: CommentStore,
) {
    private val editing = Mutex()
    private val latestEdit = mutableMapOf<String, Int>()

    fun react(comment: CommentUi, reaction: Reaction): Job {
        val remove = comment.reactions.any { it.reaction == reaction && it.viewerHasReacted }
        val toggle = { store.change(comment.id) { it.copy(reactions = it.reactions.toggled(reaction)) } }
        toggle()
        return launch(undo = toggle) {
            if (remove) actions.removeReaction(comment.id, reaction) else actions.addReaction(comment.id, reaction)
        }
    }

    /** Checks or unchecks the task list item at position [index] of the comment. */
    fun toggleTask(comment: CommentUi, index: Int, checked: Boolean): Job? {
        val body = setTaskChecked(comment.body, index, checked) ?: return null
        val edit = startEdit(comment.id)
        store.change(comment.id) { it.copy(body = body, bodyHtml = setTaskCheckedInHtml(it.bodyHtml, index, checked)) }
        val undo = {
            store.change(comment.id) {
                it.copy(
                    body = setTaskChecked(it.body, index, !checked) ?: it.body,
                    bodyHtml = setTaskCheckedInHtml(it.bodyHtml, index, !checked),
                )
            }
        }
        return launch(undo) { saveEdit(comment, body, edit) }
    }

    /** Saves a new text. Throws `GitHubException`, so that the editor can stay open and keep the text. */
    suspend fun edit(comment: CommentUi, body: String) = saveEdit(comment, body, startEdit(comment.id))

    fun delete(comment: CommentUi): Job = launch {
        actions.delete(comment)
        store.change(comment.id) { null }
    }

    fun hide(comment: CommentUi, reason: ReportedContentClassifiers): Job {
        store.change(comment.id) {
            it.copy(minimizedReason = reason.name.lowercase().replace('_', '-'), viewerCanMinimize = false, viewerCanUnminimize = true)
        }
        return launch(undo = { restoreVisibility(comment) }) { actions.minimize(comment.id, reason) }
    }

    fun unhide(comment: CommentUi): Job {
        store.change(comment.id) { it.copy(minimizedReason = null, viewerCanMinimize = true, viewerCanUnminimize = false) }
        return launch(undo = { restoreVisibility(comment) }) { actions.unminimize(comment.id) }
    }

    fun setPinned(comment: CommentUi, pinned: Boolean): Job {
        val set = { value: Boolean -> store.change(comment.id) { it.copy(isPinned = value, viewerCanPin = !value, viewerCanUnpin = value) } }
        set(pinned)
        return launch(undo = { set(!pinned) }) { if (pinned) actions.pin(comment.id) else actions.unpin(comment.id) }
    }

    private fun restoreVisibility(comment: CommentUi) = store.change(comment.id) {
        it.copy(
            minimizedReason = comment.minimizedReason,
            viewerCanMinimize = comment.viewerCanMinimize,
            viewerCanUnminimize = comment.viewerCanUnminimize,
        )
    }

    private fun startEdit(id: String): Int = (latestEdit[id] ?: 0).plus(1).also { latestEdit[id] = it }

    /** Edits are sent one after another, and an answer that arrives after a newer edit is ignored. */
    private suspend fun saveEdit(comment: CommentUi, body: String, edit: Int) {
        val saved = editing.withLock { actions.update(comment, body) }
        if (latestEdit[comment.id] == edit) {
            store.change(comment.id) {
                it.copy(body = saved.body, bodyHtml = saved.bodyHtml, editedAt = saved.editedAt, editor = saved.editor)
            }
        }
    }

    private fun launch(undo: () -> Unit = {}, block: suspend () -> Unit): Job = scope.launch {
        try {
            block()
        } catch (e: GitHubException) {
            undo()
            showMessage(e.message)
        }
    }
}

/** Creates the [CommentController] of a screen. [store] applies changes to the comments the view model holds. */
fun ScreenModel.commentController(github: GitHubClient, store: CommentStore) =
    CommentController(CommentActions(github), viewModelScope, ::showMessage, store)
