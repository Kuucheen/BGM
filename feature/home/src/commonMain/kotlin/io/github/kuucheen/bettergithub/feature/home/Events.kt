package io.github.kuucheen.bettergithub.feature.home

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** An entry of `GET /users/{login}/received_events`. Which fields the payload has depends on [type]. */
@Serializable
data class EventResponse(
    val id: String,
    val type: String,
    val actor: EventUser,
    val repo: EventRepo,
    val payload: EventPayload = EventPayload(),
    val createdAt: Instant,
)

@Serializable
data class EventUser(val login: String, val avatarUrl: String)

/** [name] has the form `owner/name`. */
@Serializable
data class EventRepo(val name: String)

@Serializable
data class EventPayload(
    val action: String? = null,
    val ref: String? = null,
    val refType: String? = null,
    val description: String? = null,
    val release: EventRelease? = null,
    val issue: EventIssue? = null,
    val pullRequest: EventPull? = null,
    val comment: EventComment? = null,
    val review: EventReview? = null,
    val discussion: EventDiscussion? = null,
)

@Serializable
data class EventRelease(
    val tagName: String,
    val name: String? = null,
    val prerelease: Boolean = false,
    val shortDescriptionHtml: String? = null,
)

@Serializable
data class EventIssue(
    val number: Int,
    val title: String,
    val state: String? = null,
    val stateReason: String? = null,
    val draft: Boolean = false,
    /** Present when the issue is really a pull request. */
    val pullRequest: EventPullLink? = null,
)

@Serializable
data class EventPullLink(val mergedAt: Instant? = null)

@Serializable
data class EventPull(val number: Int)

@Serializable
data class EventComment(val id: Long, val body: String? = null)

@Serializable
data class EventReview(val state: String? = null, val body: String? = null)

@Serializable
data class EventDiscussion(val number: Int, val title: String)
