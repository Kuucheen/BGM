package io.github.kuucheen.bettergithub.feature.notifications.background

import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.notifications.NotificationThread
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import io.github.kuucheen.bettergithub.feature.notifications.SubjectDetails
import io.github.kuucheen.bettergithub.feature.notifications.SubjectType
import io.github.kuucheen.bettergithub.feature.notifications.THREADS_PER_PAGE
import io.github.kuucheen.bettergithub.feature.notifications.findRoute
import io.github.kuucheen.bettergithub.feature.notifications.subjectDetails
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.fold

/** A notification of GitHub the way the system should show it. */
data class Alert(
    val accountId: String,
    /** Only set when it isn't obvious which account it is for. */
    val accountLogin: String?,
    val threadId: String,
    val updatedAt: Instant,
    val category: ReasonCategory,
    val repo: RepoId,
    val number: Int?,
    val title: String,
    val text: String,
    val avatarUrl: String,
    val url: String,
    /** The number is an issue or pull request, where a comment can be left without opening the app. */
    val canReply: Boolean,
) {
    /** Alerts with the same key are shown as a group. */
    val groupKey get() = "$accountId/$repo"
    val origin get() = if (number != null) "$repo #$number" else "$repo"
}

/** [outdated] are ids of threads whose alerts should disappear. */
data class CheckResult(val alerts: List<Alert> = emptyList(), val outdated: Set<String> = emptySet())

/**
 * Looks for news in the inboxes of all accounts. GitHub offers no push notifications to apps by others, so this runs in
 * regular intervals. While nothing changes, it is one request per account that doesn't even count against the rate limit.
 */
class NotificationCheck(
    private val accounts: AccountManager,
    private val preferences: NotificationPreferences,
    private val seen: SeenThreads,
) {
    suspend fun run(now: Instant = Clock.System.now()): CheckResult {
        if (!preferences.enabled.value || preferences.isQuiet(now)) return CheckResult()
        val results = accounts.state.value.accounts.filterNot { preferences.isMuted(it.id) }.map { account ->
            try {
                check(account)
            } catch (_: GitHubException) {
                // The next check may work, and will find what this one missed.
                CheckResult()
            }
        }
        return CheckResult(results.flatMap { it.alerts }, results.flatMapTo(HashSet()) { it.outdated })
    }

    private suspend fun check(account: Account): CheckResult {
        val client = accounts.clientFor(account)
        val known = seen.of(account.id)
        val (threads, isComplete) = client.newestUnread(known)
        val changes = inboxChanges(known, threads, isComplete)
        val wanted = changes.new.filter { preferences.wants(it.reason) }.take(MAX_ALERTS)
        val alerts = client.toAlerts(wanted, account)
        seen.add(account.id, threads)
        return CheckResult(alerts, changes.gone)
    }

    /** Unread threads up to the first that is [known], and whether these are all. */
    private suspend fun GitHubClient.newestUnread(known: Map<String, Instant>?): Pair<List<NotificationThread>, Boolean> {
        val threads = mutableListOf<NotificationThread>()
        var cursor: String? = null
        do {
            val page = getPage<NotificationThread>("/notifications", cursor, "is_done" to false, perPage = THREADS_PER_PAGE)
            threads += page.items
            cursor = page.nextCursor
        } while (cursor != null && known != null && threads.none(known::covers) && threads.size < MAX_THREADS)
        return threads to (cursor == null)
    }

    private suspend fun GitHubClient.toAlerts(threads: List<NotificationThread>, account: Account): List<Alert> {
        if (threads.isEmpty()) return emptyList()
        val details = subjectDetails(threads).fold(emptyMap<String, SubjectDetails>()) { all, some -> all + some }
        val login = account.login.takeIf { accounts.state.value.accounts.size > 1 }
        return threads.map { thread ->
            val route = try {
                findRoute(thread)
            } catch (_: GitHubException) {
                Route.Repo(thread.repo)
            }
            thread.toAlert(account, login, details[thread.id], "${account.host.webUrl}/${route.webPath}")
        }
    }

    private companion object {
        /** More than this at once is no help to anybody. The rest waits in the inbox. */
        const val MAX_ALERTS = 15
        const val MAX_THREADS = 150
    }
}

internal fun NotificationThread.toAlert(account: Account, accountLogin: String?, details: SubjectDetails?, url: String): Alert {
    val activity = details?.activity
    return Alert(
        accountId = account.id,
        accountLogin = accountLogin,
        threadId = id,
        updatedAt = updatedAt,
        category = reason.category,
        repo = repo,
        number = number,
        title = subject.title,
        text = activity?.let { it.login + it.summary } ?: reason.title,
        avatarUrl = activity?.avatarUrl ?: repository.owner.avatarUrl,
        url = url,
        canReply = number != null && type != SubjectType.Discussion,
    )
}
