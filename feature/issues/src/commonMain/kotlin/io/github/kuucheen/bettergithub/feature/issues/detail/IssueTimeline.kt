package io.github.kuucheen.bettergithub.feature.issues.detail

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.CommentUi
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.conversation.changeComment
import io.github.kuucheen.bettergithub.core.conversation.grouped
import io.github.kuucheen.bettergithub.core.conversation.toEntry
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.TimelinePage
import kotlinx.datetime.plus

/**
 * Events that follow each other without a gap. They take up the positions from [start] until just before [end] in the whole
 * timeline, which can be more than there are [entries] because some kinds of events aren't shown.
 */
@Immutable
data class TimelinePart(val entries: List<TimelineEntry>, val start: Int, val end: Int, val endCursor: String?) {
    /** This part extended by [next], which starts inside of it or right after it. */
    fun joinedWith(next: TimelinePart): TimelinePart =
        if (next.end <= end) this else TimelinePart((entries + next.entries).distinctBy { it.id }, start, next.end, next.endCursor)
}

/** What a list shows: an event, or a gap that can be filled with the events after [cursor]. */
sealed interface TimelineLine {
    val key: String

    data class Entry(val entry: TimelineEntry) : TimelineLine {
        override val key get() = entry.id
    }

    data class Gap(val hidden: Int, val cursor: String?) : TimelineLine {
        override val key get() = "gap-$cursor"
    }
}

/**
 * The timeline of an issue. Long ones are loaded from both ends, like on github.com, so there can be gaps between the [parts].
 */
@Immutable
data class IssueTimeline(val parts: List<TimelinePart>) {
    val entries: List<TimelineEntry> get() = parts.flatMap { it.entries }

    /** Where to continue to find out what happened since the timeline was loaded. */
    val endCursor: String? get() = parts.lastOrNull()?.endCursor

    /** Adds newly loaded events and closes the gaps they fill. */
    operator fun plus(part: TimelinePart): IssueTimeline {
        val sorted = (parts + part).sortedBy { it.start }
        val joined = sorted.drop(1).fold(mutableListOf(sorted.first())) { result, next ->
            if (next.start <= result.last().end) result[result.lastIndex] = result.last().joinedWith(next) else result += next
            result
        }
        return IssueTimeline(joined)
    }

    /** Shows something the viewer just wrote, before the timeline is asked for what is new. */
    fun withOwn(entry: TimelineEntry): IssueTimeline {
        val last = parts.lastOrNull() ?: TimelinePart(emptyList(), 0, 0, null)
        return IssueTimeline(parts.dropLast(1) + last.copy(entries = last.entries + entry))
    }

    /**
     * Adds what happened since the event at the cursor [after], the end of this timeline. That doesn't rely on GitHub's
     * counts, which no longer match after something was deleted.
     */
    fun withNew(part: TimelinePart, after: String?): IssueTimeline {
        val last = parts.lastOrNull() ?: return IssueTimeline(listOf(part))
        val extended = last.copy(
            entries = (last.entries + part.entries).distinctBy { it.id },
            end = maxOf(last.end, part.end),
            endCursor = if (last.endCursor == after) part.endCursor ?: after else last.endCursor,
        )
        return IssueTimeline(parts.dropLast(1) + extended)
    }

    fun changeComment(id: String, change: (CommentUi) -> CommentUi?) =
        IssueTimeline(parts.map { it.copy(entries = it.entries.changeComment(id, change)) })

    fun lines(): List<TimelineLine> {
        // Parts can overlap when something was deleted between loading them.
        val seen = mutableSetOf<String>()
        return parts.flatMapIndexed { index, part ->
            val next = parts.getOrNull(index + 1)
            val gap = next?.let { TimelineLine.Gap(it.start - part.end, part.endCursor) }
            part.entries.filter { seen.add(it.id) }.grouped().map(TimelineLine::Entry) + listOfNotNull(gap)
        }
    }

    companion object {
        fun of(vararg parts: TimelinePart): IssueTimeline = parts.fold(IssueTimeline(emptyList())) { timeline, part -> timeline + part }
    }
}

/** [fromEnd] tells that these are the last events. Otherwise GitHub's count includes everything from the first one on. */
internal fun TimelinePage.toPart(number: Int, fromEnd: Boolean = false): TimelinePart {
    val size = nodes.orEmpty().size
    val start = totalCount - if (fromEnd) size else filteredCount
    return TimelinePart(nodes.orEmpty().mapNotNull { it?.issueTimelineItem?.toEntry(number) }, start, start + size, pageInfo.endCursor)
}
