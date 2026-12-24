package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlin.time.Instant

/** GitHub returns at most this many notifications at once. */
internal const val THREADS_PER_PAGE = 50

internal suspend fun GitHubClient.markThreadRead(threadId: String): Unit = patch("/notifications/threads/$threadId")

/** Takes the thread out of the inbox. GitHub's API has no way back. */
internal suspend fun GitHubClient.markThreadDone(threadId: String) = delete("/notifications/threads/$threadId")

/** Marks everything as read that was last updated before [until], in one request. */
internal suspend fun GitHubClient.markAllRead(until: Instant): Unit =
    put("/notifications", jsonBody("last_read_at" to until, "read" to true))

/** No more notifications until the user takes part or is mentioned, unless they watch the repository. */
internal suspend fun GitHubClient.unsubscribe(threadId: String) = delete("/notifications/threads/$threadId/subscription")

/** Like [unsubscribe], but also silences threads in watched repositories. */
internal suspend fun GitHubClient.ignoreThread(threadId: String): Unit =
    put("/notifications/threads/$threadId/subscription", jsonBody("ignored" to true))

internal suspend fun GitHubClient.comment(repo: RepoId, number: Int, text: String): Unit =
    post("/repos/$repo/issues/$number/comments", jsonBody("body" to text))
