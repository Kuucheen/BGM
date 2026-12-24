package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueTimelineItemsItemType
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestTimelineItemsItemType
import kotlin.time.Instant

/**
 * One entry of the timeline of an issue or pull request. Get them with `issueTimelineItem.toEntry()` or
 * `pullTimelineItem.toEntry()`, combine neighbours with [grouped] and show them with [timeline].
 */
@Immutable
sealed interface TimelineEntry {
    /** Unique within the timeline, also usable as key of a list. */
    val id: String
    val createdAt: Instant

    data class Comment(val comment: CommentUi) : TimelineEntry {
        override val id get() = comment.id
        override val createdAt get() = comment.createdAt
    }

    /** A review of a pull request. Its threads are not included; draw them with the `reviewContent` slot of [timeline]. */
    data class Review(
        val comment: CommentUi,
        val state: PullRequestReviewState,
        val submittedAt: Instant,
        val commentCount: Int,
        val commitOid: String?,
        /** Names of the teams the review was given for. */
        val teams: List<String> = emptyList(),
        /** Approvals only count towards the required ones when the author has write access. */
        val authorHasWriteAccess: Boolean = false,
    ) : TimelineEntry {
        override val id get() = comment.id
        override val createdAt get() = submittedAt
    }

    /** Pushed commits, oldest first. */
    data class Commits(override val id: String, override val createdAt: Instant, val commits: List<CommitUi>) : TimelineEntry

    /** Comments on a commit of a pull request, outside of a review. */
    data class CommitThread(
        override val id: String,
        override val createdAt: Instant,
        val commit: CommitUi,
        val path: String?,
        val comments: List<CommentUi>,
    ) : TimelineEntry

    /** Everything else: a line of text with an icon. */
    data class Event(
        override val id: String,
        override val createdAt: Instant,
        val actor: ActorUi?,
        val change: TimelineChange,
    ) : TimelineEntry

    /** Separates what the viewer has already seen from newer commits. */
    data class NewChanges(override val id: String, override val createdAt: Instant, val lastSeenOid: String) : TimelineEntry

    /** An entry another module draws itself with the `custom` slot of [timeline]. */
    data class Custom(override val id: String, override val createdAt: Instant, val content: Any) : TimelineEntry
}

/** What a [TimelineEntry.Event] is about. Changes of the same kind can be combined, see [grouped]. */
@Immutable
sealed interface TimelineChange {
    data class Labels(val added: List<LabelUi>, val removed: List<LabelUi>) : TimelineChange
    data class Assignees(val added: List<ActorUi>, val removed: List<ActorUi>) : TimelineChange
    data class ReviewRequests(val added: List<ActorUi>, val removed: List<ActorUi>) : TimelineChange

    /** Other issues and pull requests that mention this one. */
    data class Mentions(val subjects: List<LinkedSubject>) : TimelineChange

    /** Commits that mention this issue or pull request in their message. */
    data class CommitMentions(val commits: List<CommitUi>) : TimelineChange

    /** Any other event. [subjects] and [commits] are listed below the [text]. */
    data class Other(
        val icon: ImageVector,
        val text: List<EventText>,
        val tone: EventTone = EventTone.Default,
        val subjects: List<LinkedSubject> = emptyList(),
        val commits: List<CommitUi> = emptyList(),
        val messageHtml: String? = null,
    ) : TimelineChange
}

/** The color of the round icon in front of an event. */
enum class EventTone { Default, Open, Done, Closed, Neutral }

/** A piece of the sentence that describes an event. */
@Immutable
sealed interface EventText {
    data class Plain(val text: String) : EventText
    data class Strong(val text: String) : EventText
    data class Struck(val text: String) : EventText
    data class Actor(val actor: ActorUi) : EventText
    data class Label(val name: String, val color: String) : EventText

    /** A commit hash. */
    data class Code(val text: String, val url: String?) : EventText
    data class Branch(val name: String) : EventText
    data class Link(val text: String, val url: String) : EventText
}

/** Kinds of events to ask GitHub for with the `itemTypes` argument. Leaves out the ones that are never shown. */
val ISSUE_TIMELINE_TYPES: List<IssueTimelineItemsItemType> = IssueTimelineItemsItemType.knownEntries -
    setOf(
        IssueTimelineItemsItemType.SUBSCRIBED_EVENT,
        IssueTimelineItemsItemType.UNSUBSCRIBED_EVENT,
        IssueTimelineItemsItemType.MENTIONED_EVENT,
    )

/** Like [ISSUE_TIMELINE_TYPES]. Review threads belong to their review and are loaded separately. */
val PULL_TIMELINE_TYPES: List<PullRequestTimelineItemsItemType> = PullRequestTimelineItemsItemType.knownEntries - setOf(
    PullRequestTimelineItemsItemType.SUBSCRIBED_EVENT,
    PullRequestTimelineItemsItemType.UNSUBSCRIBED_EVENT,
    PullRequestTimelineItemsItemType.MENTIONED_EVENT,
    PullRequestTimelineItemsItemType.PULL_REQUEST_REVIEW_THREAD,
)

/** Changes the comment with [id] anywhere in the timeline, or removes it when [change] returns null. */
fun List<TimelineEntry>.changeComment(id: String, change: (CommentUi) -> CommentUi?): List<TimelineEntry> = mapNotNull { entry ->
    when {
        entry is TimelineEntry.Comment && entry.id == id -> change(entry.comment)?.let(TimelineEntry::Comment)
        entry is TimelineEntry.Review && entry.id == id -> change(entry.comment)?.let { entry.copy(comment = it) }
        entry is TimelineEntry.CommitThread && entry.comments.any { it.id == id } ->
            entry.copy(comments = entry.comments.mapNotNull { if (it.id == id) change(it) else it }).takeIf { it.comments.isNotEmpty() }
        else -> entry
    }
}
