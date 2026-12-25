package io.github.kuucheen.bettergithub.feature.discussions.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.CommentController
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.ComposerState
import io.github.kuucheen.bettergithub.core.conversation.MetadataController
import io.github.kuucheen.bettergithub.core.conversation.commentController
import io.github.kuucheen.bettergithub.core.conversation.composerState
import io.github.kuucheen.bettergithub.core.conversation.metadataController
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.DiscussionCloseReason
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi
import io.github.kuucheen.bettergithub.feature.discussions.graphql.DiscussionDetailsQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive

/** A comment shown above the others because it isn't among those that are loaded yet. [title] says why it is there. */
@Immutable
data class SingledOut(val thread: ThreadUi, val title: String)

/** Where the list should scroll to. Not a data class, so that going to the same comment again works too. */
class CommentTarget(val databaseId: Long) {
    /** Lists compose their items again and again, but scrolling to one of them must happen only once. */
    var isThreadReached = false
    var isReplyReached = false
}

class DiscussionModel(
    private val start: Route.Discussion,
    private val github: GitHubClient,
    private val drafts: DraftStore,
) : ScreenModel() {
    private val api = DiscussionApi(github)
    private val source = ThreadSource(github)

    val discussion: Loader<DiscussionDetails> = loader {
        github.cachedQuery(DiscussionDetailsQuery(start.repo.owner, start.repo.name, start.number)).map { cached ->
            Cached(cached.value.repository?.toDetails() ?: throw GitHubException.NotFound(), cached.isFresh)
        }
    }

    private val current: DiscussionDetails get() = discussion.state.value.valueOrNull ?: throw GitHubException.NotFound()

    private val _sort = MutableStateFlow(CommentSort.Oldest)
    val sort: StateFlow<CommentSort> = _sort.asStateFlow()

    /** The comments. Use it only when [discussion] is there. */
    val threads: Pager<ThreadUi> = pager(ThreadUi::id) { cursor -> source.page(current.id, _sort.value, cursor) }

    private val _singledOut = MutableStateFlow<SingledOut?>(null)
    val singledOut: StateFlow<SingledOut?> = _singledOut.asStateFlow()

    private val _target = MutableStateFlow<CommentTarget?>(null)
    val target: StateFlow<CommentTarget?> = _target.asStateFlow()

    private var openedLink = false

    val composer: ComposerState = composerState(drafts, "${start.repo}#${start.number}")
    private val replyComposers = mutableMapOf<String, ComposerState>()

    private val _replyingTo = MutableStateFlow<ThreadUi?>(null)

    /** The comment the viewer writes a reply to. */
    val replyingTo: StateFlow<ThreadUi?> = _replyingTo.asStateFlow()

    val comments: CommentController = commentController(github) { id, change ->
        discussion.update { if (it.body.id == id) it.copy(body = change(it.body) ?: it.body) else it }
        changeComment(id) { reply -> change(reply.comment)?.let { reply.copy(comment = it) } }
    }

    val metadata: MetadataController = metadataController(github) { change ->
        discussion.update { it.copy(metadata = change(it.metadata)) }
    }

    fun refresh() {
        discussion.refresh()
        threads.refresh()
    }

    fun sortBy(sort: CommentSort) {
        if (sort == _sort.value) return
        _sort.value = sort
        _singledOut.value = null
        threads.refresh(clear = true)
    }

    private fun changeComment(id: String, change: (ReplyUi) -> ReplyUi?) {
        discussion.update { if (it.answer?.id == id) it.copy(answer = change(it.answer)) else it }
        changeThreads { if (it.containsId(id)) it.changeComment(id, change) else it }
    }

    private fun changeThreads(change: (ThreadUi) -> ThreadUi?) {
        val before = threads.state.value.items.size
        threads.update { it.mapNotNull(change) }
        val removed = before - threads.state.value.items.size
        if (removed > 0) discussion.update { it.copy(commentCount = it.commentCount - removed) }
        _singledOut.update { single -> single?.let { change(it.thread) }?.let { single.copy(thread = it) } }
    }

    /** Goes to the comment of the link that opened this screen. */
    fun openLinkedComment() {
        if (openedLink) return
        openedLink = true
        start.commentId?.let { showComment(it, "Linked comment") }
    }

    /** Scrolls to a comment. One that isn't loaded yet is put above the others, below the [title]. */
    fun showComment(databaseId: Long, title: String) {
        action("show-$databaseId") {
            val loaded = threads.state.first { !it.loading }.items
            if (loaded.none { it.contains(databaseId) } && _singledOut.value?.thread?.contains(databaseId) != true) {
                val thread = source.find(current.id, databaseId)
                    ?: throw GitHubException.Validation("This comment couldn't be found. Maybe it was deleted.")
                if (loaded.any { it.id == thread.id }) {
                    threads.update { list -> list.map { if (it.id == thread.id) thread else it } }
                } else {
                    _singledOut.value = SingledOut(thread, title)
                }
            }
            _target.value = CommentTarget(databaseId)
        }
    }

    fun loadEarlierReplies(thread: ThreadUi) {
        action("replies-${thread.id}") {
            val loaded = source.earlierReplies(thread)
            changeThreads { if (it.id == thread.id) it.withEarlier(loaded) else it }
        }
    }

    /** Throws `GitHubException`, like all other functions the comment boxes call. */
    suspend fun comment(text: String) {
        val thread = api.comment(current.id, text)
        when {
            _sort.value == CommentSort.Newest -> threads.update { listOf(thread) + it }
            threads.state.value.endReached -> threads.update { it + thread }
            else -> _singledOut.value = SingledOut(thread, "Your comment")
        }
        discussion.update { it.copy(commentCount = it.commentCount + 1) }
        thread.top.comment.databaseId?.let { _target.value = CommentTarget(it) }
    }

    fun replyComposer(threadId: String): ComposerState =
        replyComposers.getOrPut(threadId) { composerState(drafts, "${start.repo}#${start.number}:reply:$threadId") }

    fun startReply(thread: ThreadUi) {
        replyComposer(thread.id).expand()
        _replyingTo.value = thread
    }

    fun cancelReply() {
        _replyingTo.value = null
    }

    suspend fun reply(threadId: String, text: String) {
        val reply = api.comment(current.id, text, replyTo = threadId).top
        changeThreads { if (it.id == threadId) it.copy(replies = it.replies + reply) else it }
    }

    /** Quotes a comment where the answer to it belongs: below that comment, or below the discussion for its own text. */
    fun quote(comment: CommentUi) {
        val threads = listOfNotNull(_singledOut.value?.thread) + threads.state.value.items
        val thread = threads.firstOrNull { it.containsId(comment.id) } ?: return composer.quote(comment)
        startReply(thread)
        replyComposer(thread.id).quote(comment)
    }

    /** [id] belongs to the discussion or to one of its comments. */
    fun toggleUpvote(id: String, upvotes: Upvotes) {
        val toggle = {
            discussion.update { if (it.id == id) it.copy(upvotes = it.upvotes.toggled()) else it }
            changeComment(id) { it.copy(upvotes = it.upvotes.toggled()) }
        }
        toggle()
        action("upvote-$id", onError = { toggle() }) { api.setUpvoted(id, !upvotes.hasUpvoted) }
    }

    fun setAnswer(comment: ReplyUi, isAnswer: Boolean) {
        val previous = current.answer
        showAnswer(comment.takeIf { isAnswer })
        action("answer", onError = { showAnswer(previous) }) { api.setAnswer(comment.id, isAnswer) }
    }

    private fun showAnswer(answer: ReplyUi?) {
        discussion.update { it.copy(answer = answer?.withAnswer(answer.id)) }
        changeThreads { it.withAnswer(answer?.id) }
    }

    fun vote(option: PollOptionUi) {
        action(VOTE) {
            val poll = api.vote(option.id)
            discussion.update { it.copy(poll = poll) }
        }
    }

    suspend fun close(text: String, reason: DiscussionCloseReason) {
        commentFirst(text)
        api.close(current.id, reason)
        showState(isClosed = true, reason)
    }

    suspend fun reopen(text: String) {
        commentFirst(text)
        api.reopen(current.id)
        showState(isClosed = false, reason = null)
    }

    /** Empties the comment box right away, so that trying again after an error doesn't post the comment twice. */
    private suspend fun commentFirst(text: String) {
        if (text.isBlank()) return
        comment(text)
        composer.discard()
    }

    private fun showState(isClosed: Boolean, reason: DiscussionCloseReason?) = discussion.update {
        it.copy(
            isClosed = isClosed,
            closeReason = reason,
            permissions = it.permissions.copy(canClose = !isClosed, canReopen = isClosed),
        )
    }

    /** For the menu, where nothing has been written. */
    fun closeNow(reason: DiscussionCloseReason) {
        action("state") { close("", reason) }
    }

    fun reopenNow() {
        action("state") { reopen("") }
    }

    suspend fun editTitle(title: String) {
        api.editTitle(current.id, title)
        discussion.update { it.copy(title = title) }
    }

    suspend fun categories(): List<CategoryUi> = api.categories(start.repo)

    fun setCategory(category: CategoryUi) {
        val previous = current.category
        discussion.update { it.copy(category = category) }
        action("category", onError = { discussion.update { it.copy(category = previous) } }) { api.setCategory(current.id, category) }
    }

    fun delete(onDone: () -> Unit) {
        action("delete") {
            api.delete(current.id)
            if (viewModelScope.isActive) onDone()
        }
    }

    companion object {
        const val VOTE = "vote"
    }
}
