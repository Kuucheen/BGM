package io.github.kuucheen.bettergithub.core.conversation

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.markup.setHtmlTaskChecked
import io.github.kuucheen.bettergithub.core.markup.setMarkdownTaskChecked
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.ReportedContentClassifiers
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.toggled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    internal val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
    private val store: CommentStore,
) {
    private val editing = Mutex()
    private val reacting = Mutex()
    private val latestEdit = mutableMapOf<String, Int>()

    fun react(comment: CommentUi, reaction: Reaction): Job {
        val remove = comment.reactions.any { it.reaction == reaction && it.viewerHasReacted }
        val toggle = { store.change(comment.id) { it.copy(reactions = it.reactions.toggled(reaction)) } }
        toggle()
        return launch(undo = toggle) {
            reacting.withLock {
                if (remove) actions.removeReaction(comment.id, reaction) else actions.addReaction(comment.id, reaction)
            }
        }
    }

    /** Checks or unchecks the task list item at position [index] of the comment. */
    fun toggleTask(comment: CommentUi, index: Int, checked: Boolean): Job? {
        val body = setMarkdownTaskChecked(comment.body, index, checked)
        if (body == comment.body) return null
        val edit = startEdit(comment.id)
        store.change(comment.id) { it.copy(body = body, bodyHtml = setHtmlTaskChecked(it.bodyHtml, index, checked)) }
        val undo = {
            store.change(comment.id) {
                it.copy(
                    body = setMarkdownTaskChecked(it.body, index, !checked),
                    bodyHtml = setHtmlTaskChecked(it.bodyHtml, index, !checked),
                )
            }
        }
        return launch(undo) {
            saveEdit(comment, edit) { current ->
                if (taskLine(current, index) != taskLine(comment.body, index)) throw GitHubException.Conflict(CHANGED_LIST)
                setMarkdownTaskChecked(current, index, checked)
            }
        }
    }

    /**
     * Saves a new text that was written for the text [base]. Throws `GitHubException`, so that the editor can stay open and
     * keep the text. When somebody else changed the comment meanwhile, their text is shown and passed to [onConflict]
     * instead of being replaced.
     */
    suspend fun edit(comment: CommentUi, body: String, base: String = comment.body, onConflict: (current: String) -> Unit = {}) =
        saveEdit(comment, startEdit(comment.id)) { current ->
            if (!current.isSameText(base) && !current.isSameText(body)) {
                onConflict(current)
                throw GitHubException.Conflict(CHANGED_TEXT)
            }
            body
        }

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
        val set = {
            value: Boolean -> store.change(comment.id) { it.copy(isPinned = value, viewerCanPin = !value, viewerCanUnpin = value) }
        }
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

    /**
     * Applies [change] to the text GitHub has now, because what is on screen can be old. Edits are sent one after another, and
     * an answer that arrives after a newer edit is ignored.
     */
    private suspend fun saveEdit(comment: CommentUi, edit: Int, change: (current: String) -> String) = editing.withLock {
        val current = actions.load(comment.id)
        val body = try {
            change(current.body)
        } catch (e: GitHubException.Conflict) {
            showText(current)
            throw e
        }
        val saved = if (body == current.body) current else actions.update(comment, body)
        if (latestEdit[comment.id] == edit) showText(saved)
    }

    private fun showText(saved: CommentUi) = store.change(saved.id) {
        it.copy(body = saved.body, bodyHtml = saved.bodyHtml, editedAt = saved.editedAt, editor = saved.editor)
    }

    private fun launch(undo: () -> Unit = {}, block: suspend () -> Unit): Job = scope.launchChange(showMessage, undo, block)
}

private const val CHANGED_LIST = "Somebody changed this text meanwhile. Please try again."
private const val CHANGED_TEXT =
    "Somebody changed this text while you were editing. \"Update comment\" now replaces their version, \"Cancel\" shows it."

/** The line of the task list item at position [index] as if it was checked, or null if there is no such item. */
private fun taskLine(markdown: String, index: Int): String? =
    setMarkdownTaskChecked(markdown, index, true).lines()
        .zip(setMarkdownTaskChecked(markdown, index, false).lines())
        .firstOrNull { (checked, unchecked) -> checked != unchecked }?.first?.trim()

private fun String.isSameText(other: String) = lines() == other.lines()

/** Creates the [CommentController] of a screen. [store] applies changes to the comments the view model holds. */
fun ScreenModel.commentController(github: GitHubClient, store: CommentStore) =
    CommentController(CommentActions(github), viewModelScope, ::showMessage, store)
