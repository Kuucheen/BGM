package io.github.kuucheen.bettergithub.feature.notifications.inbox

import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Saved notifications and custom filters. GitHub has no API for either, so they are kept on the device, per account. */
class InboxStore(private val recent: RecentStore) {
    val saved: Flow<List<NotificationThread>> = recent.observe(SAVED).map { entries -> entries.mapNotNull { decode<NotificationThread>(it) } }
    val filters: Flow<List<CustomFilter>> = recent.observe(FILTERS).map { entries -> entries.mapNotNull { decode<CustomFilter>(it) } }

    /** Whole notifications are stored, so that the list doesn't need a request for each of them. */
    fun save(threads: List<NotificationThread>) {
        val rest = savedThreads().filter { old -> threads.none { it.id == old.id } }
        recent.set(SAVED, (threads + rest).take(MAX_SAVED).map { GitHubClient.json.encodeToString(it) })
    }

    fun unsave(threadIds: Set<String>) = recent.set(SAVED, savedThreads().filter { it.id !in threadIds }.map { GitHubClient.json.encodeToString(it) })

    fun setFilters(filters: List<CustomFilter>) = recent.set(FILTERS, filters.map { GitHubClient.json.encodeToString(it) })

    private fun savedThreads() = recent.observe(SAVED).value.mapNotNull { decode<NotificationThread>(it) }

    private inline fun <reified T> decode(text: String): T? = runCatching { GitHubClient.json.decodeFromString<T>(text) }.getOrNull()

    private companion object {
        const val SAVED = "saved_notifications"
        const val FILTERS = "notification_filters"
        const val MAX_SAVED = 500
    }
}
