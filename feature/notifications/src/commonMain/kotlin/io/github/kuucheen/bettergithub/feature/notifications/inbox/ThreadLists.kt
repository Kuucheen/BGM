package io.github.kuucheen.bettergithub.feature.notifications.inbox

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

enum class Grouping(val title: String) { Date("Date"), Repository("Repository") }

/** Threads under one heading. [repo] is set when they are grouped by repository. */
data class ThreadGroup(val title: String, val threads: List<NotificationThread>, val repo: RepoId? = null)

/** Groups a list that is sorted by time. Repositories are in the order of their latest notification. */
internal fun List<NotificationThread>.groupedBy(grouping: Grouping, now: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): List<ThreadGroup> =
    when (grouping) {
        Grouping.Repository -> groupBy { it.repository.fullName }.map { (name, threads) -> ThreadGroup(name, threads, threads.first().repo) }
        Grouping.Date -> {
            val today = now.toLocalDateTime(zone).date
            groupBy { dateTitle(it.updatedAt.toLocalDateTime(zone).date.daysUntil(today)) }.map { (title, threads) -> ThreadGroup(title, threads) }
        }
    }

private fun dateTitle(daysAgo: Int) = when {
    daysAgo <= 0 -> "Today"
    daysAgo == 1 -> "Yesterday"
    daysAgo < 7 -> "Last 7 days"
    daysAgo < 30 -> "Last 30 days"
    else -> "Older"
}

/**
 * Updates a [loaded] list with its [newest] page, without losing the older pages or the place in the list. What is
 * missing between the newest entries was read or marked as done elsewhere.
 */
internal fun mergeNewest(loaded: List<NotificationThread>, newest: List<NotificationThread>, isComplete: Boolean): List<NotificationThread> {
    if (isComplete || newest.isEmpty()) return newest
    val ids = newest.mapTo(HashSet()) { it.id }
    val oldest = newest.last().updatedAt
    return newest + loaded.filter { it.id !in ids && it.updatedAt <= oldest }
}
