package io.github.kuucheen.bettergithub.feature.notifications.background

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import kotlin.time.Instant
import kotlinx.serialization.json.Json

/**
 * Remembers which notifications the user already knows, from the inbox or from the system, so that none of them is
 * announced twice. Stores the time of the last update by thread id, separately for every account.
 */
class SeenThreads(private val settings: AppSettings) {
    /** Null before the first check. */
    fun of(accountId: String): Map<String, Instant>? =
        stored(accountId).value.ifEmpty { null }?.let { runCatching { Json.decodeFromString<Map<String, Instant>>(it) }.getOrNull() }

    fun add(accountId: String, threads: List<NotificationThread>) {
        val times = of(accountId).orEmpty() + threads.associate { it.id to it.updatedAt }
        val latest = times.entries.sortedByDescending { it.value }.take(LIMIT).associate { it.key to it.value }
        stored(accountId).value = Json.encodeToString(latest)
    }

    /** Starts over, so that nothing from the time without checks is announced later. */
    fun forget(accountId: String) {
        stored(accountId).value = ""
    }

    private fun stored(accountId: String) = settings.string("notifications_seen:$accountId", "")

    private companion object {
        const val LIMIT = 300
    }
}

/** What happened between two checks: [new] threads, and ids of those that are [gone] because they were read or done elsewhere. */
internal data class InboxChanges(val new: List<NotificationThread>, val gone: Set<String>)

/**
 * Compares the [newest] unread threads with what was [seen] before. Without a previous check nothing is new, so the first
 * one doesn't announce months of notifications. Unless the list [isComplete], older threads may still be in the rest of it.
 */
internal fun inboxChanges(seen: Map<String, Instant>?, newest: List<NotificationThread>, isComplete: Boolean): InboxChanges {
    if (seen == null) return InboxChanges(emptyList(), emptySet())
    val unread = newest.filter { it.unread }
    val unreadIds = unread.mapTo(HashSet()) { it.id }
    val oldest = newest.minOfOrNull { it.updatedAt }
    return InboxChanges(
        new = unread.filterNot { seen.covers(it) },
        gone = seen.filter { (id, time) -> id !in unreadIds && (isComplete || oldest != null && time >= oldest) }.keys,
    )
}

internal fun Map<String, Instant>.covers(thread: NotificationThread) = this[thread.id]?.let { it >= thread.updatedAt } == true
