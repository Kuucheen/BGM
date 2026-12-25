package io.github.kuucheen.bettergithub.feature.notifications

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

internal val noon = Instant.parse("2026-03-10T12:00:00Z")

internal fun thread(
    id: String,
    title: String = "Title $id",
    repo: String = "cli/cli",
    type: SubjectType = SubjectType.Issue,
    reason: Reason = Reason.Mention,
    unread: Boolean = true,
    hoursAgo: Int = 0,
    url: String? = "https://api.github.com/repos/$repo/issues/$id",
    latestCommentUrl: String? = null,
) = NotificationThread(
    id = id,
    reasonName = reason.apiName,
    unread = unread,
    updatedAt = noon - hoursAgo.hours,
    subject = NotificationThread.Subject(title, type.apiName, url, latestCommentUrl),
    repository = NotificationThread.Repository(repo, owner = NotificationThread.Owner(repo.substringBefore('/'), "")),
)
