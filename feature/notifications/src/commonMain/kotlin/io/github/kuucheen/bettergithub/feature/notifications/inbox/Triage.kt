package io.github.kuucheen.bettergithub.feature.notifications.inbox

import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.notifications.ignoreThread
import io.github.kuucheen.bettergithub.feature.notifications.markAllRead
import io.github.kuucheen.bettergithub.feature.notifications.markThreadDone
import io.github.kuucheen.bettergithub.feature.notifications.markThreadRead
import io.github.kuucheen.bettergithub.feature.notifications.unsubscribe
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TriageAction(val done: String) {
    Done("marked as done"),
    Read("marked as read"),
    Unsubscribe("unsubscribed and marked as done"),
    Ignore("ignored and marked as done"),
}

/** One change of one or many notifications. With [everything] the list is all there is, which GitHub can do at once. */
class TriageStep(val action: TriageAction, val threads: List<NotificationThread>, val everything: Boolean = false) {
    val message get() = "${plural(threads.size, "notification")} ${action.done}"
}

/**
 * What the user did that lists from GitHub may not know yet. The time tells how recent the thread was back then:
 * once something new happens in it, the change no longer counts and the notification is back.
 */
data class LocalChanges(
    val done: Map<String, Instant> = emptyMap(),
    val read: Map<String, Instant> = emptyMap(),
) {
    /** [thread] as the user should see it, or null if they are done with it. */
    fun applyTo(thread: NotificationThread): NotificationThread? = when {
        done.covers(thread) -> null
        thread.unread && read.covers(thread) -> thread.copy(unread = false)
        else -> thread
    }

    operator fun plus(step: TriageStep): LocalChanges {
        val times = step.threads.associate { it.id to it.updatedAt }
        return if (step.action == TriageAction.Read) copy(read = read + times) else copy(done = done + times)
    }

    fun minus(action: TriageAction, threads: List<NotificationThread>): LocalChanges {
        val ids = threads.mapTo(HashSet()) { it.id }
        return if (action == TriageAction.Read) copy(read = read - ids) else copy(done = done - ids)
    }

    private fun Map<String, Instant>.covers(thread: NotificationThread) = this[thread.id]?.let { thread.updatedAt <= it } == true
}

/**
 * Carries out what the user does with notifications. Everything shows at once but is only sent to GitHub when the time
 * to undo is over, since GitHub can't take it back. It outlives the screen, so leaving the inbox loses nothing.
 */
class Triage(
    private val accounts: AccountManager,
    private val github: GitHubClient,
    private val platform: NotificationPlatform?,
    private val scope: CoroutineScope,
) {
    private class Order(val step: TriageStep, val client: GitHubClient)

    private val _changes = MutableStateFlow(LocalChanges())
    val changes: StateFlow<LocalChanges> = _changes.asStateFlow()

    private val _undoable = MutableStateFlow<TriageStep?>(null)

    /** The latest step while it can still be undone. */
    val undoable: StateFlow<TriageStep?> = _undoable.asStateFlow()

    private val problems = Channel<String>(Channel.BUFFERED)
    val errors: Flow<String> = problems.receiveAsFlow()

    private val orders = Channel<Order>(Channel.UNLIMITED)
    private var countdown: Job? = null

    /** Belongs to the account of the [undoable] step, which may no longer be the active one when the step is sent. */
    private var undoableClient: GitHubClient = github

    init {
        scope.launch { for (order in orders) carryOut(order) }
    }

    /** Does [step] and offers to undo it for a few seconds. */
    fun perform(step: TriageStep) {
        if (step.threads.isEmpty()) return
        commit()
        apply(step)
        undoableClient = currentClient()
        _undoable.value = step
        countdown = scope.launch {
            delay(UNDO_TIME)
            commit()
        }
    }

    /** Marks a thread as read because the user opens it. */
    fun opened(thread: NotificationThread) {
        if (!thread.unread) return
        val step = TriageStep(TriageAction.Read, listOf(thread))
        apply(step)
        orders.trySend(Order(step, currentClient()))
    }

    fun undo() {
        countdown?.cancel()
        _undoable.getAndUpdate { null }?.let { step -> _changes.update { it.minus(step.action, step.threads) } }
    }

    /** Sends the latest step now, for example because the user leaves the app. */
    fun commit() {
        countdown?.cancel()
        _undoable.getAndUpdate { null }?.let { orders.trySend(Order(it, undoableClient)) }
    }

    private fun apply(step: TriageStep) {
        _changes.update { it + step }
        platform?.dismiss(step.threads.map { it.id })
    }

    private fun currentClient() = accounts.state.value.active?.let(accounts::clientFor) ?: github

    private suspend fun carryOut(order: Order) {
        val step = order.step
        if (step.action == TriageAction.Read && step.everything) {
            attempt(step, step.threads) { order.client.markAllRead(until = step.threads.maxOf { it.updatedAt } + 1.seconds) }
            return
        }
        // One after the other, as GitHub asks for with requests that change something.
        step.threads.forEachIndexed { index, thread ->
            val succeeded = attempt(step, step.threads.drop(index)) { order.client.send(step.action, thread.id) }
            if (!succeeded) return
        }
    }

    /** Runs [request], waits if GitHub asks to slow down, and brings [affected] back if it fails for good. */
    private suspend fun attempt(step: TriageStep, affected: List<NotificationThread>, request: suspend () -> Unit): Boolean {
        var waits = 0
        while (true) {
            try {
                request()
                return true
            } catch (e: GitHubException) {
                when {
                    e is GitHubException.NotFound -> return true
                    e is GitHubException.RateLimited && waits < MAX_WAITS -> {
                        waits++
                        delay(e.resetAt?.let { it - Clock.System.now() }?.coerceIn(5.seconds, 2.minutes) ?: 1.minutes)
                    }
                    else -> {
                        _changes.update { it.minus(step.action, affected) }
                        problems.trySend("${plural(affected.size, "notification")} couldn't be ${step.action.done}. ${e.message}")
                        return false
                    }
                }
            }
        }
    }

    private suspend fun GitHubClient.send(action: TriageAction, threadId: String) {
        when (action) {
            TriageAction.Read -> return markThreadRead(threadId)
            TriageAction.Unsubscribe -> unsubscribe(threadId)
            TriageAction.Ignore -> ignoreThread(threadId)
            TriageAction.Done -> Unit
        }
        markThreadDone(threadId)
    }

    private companion object {
        val UNDO_TIME = 5.seconds
        const val MAX_WAITS = 3
    }
}
