package io.github.kuucheen.bettergithub.feature.notifications.background

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.notifications.comment
import io.github.kuucheen.bettergithub.feature.notifications.markThreadDone
import io.github.kuucheen.bettergithub.feature.notifications.markThreadRead

/** What can be done from a system notification, for the account it belongs to. Every function throws if GitHub refuses or can't be reached. */
class AlertActions(private val accounts: AccountManager) {
    suspend fun markRead(accountId: String, threadId: String) = client(accountId)?.markThreadRead(threadId)

    suspend fun markDone(accountId: String, threadId: String) = client(accountId)?.markThreadDone(threadId)

    suspend fun reply(accountId: String, repo: RepoId, number: Int, text: String) = client(accountId)?.comment(repo, number, text)

    /** The user may have signed out while the notification was still there. */
    private fun client(accountId: String): GitHubClient? =
        accounts.state.value.accounts.firstOrNull { it.id == accountId }?.let(accounts::clientFor)
}
