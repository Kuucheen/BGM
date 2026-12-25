package io.github.kuucheen.bettergithub.core.conversation

import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlin.time.Duration.Companion.hours

/** Changes by the same person belong together when they are not further apart than this. */
private val GROUP_WINDOW = 1.hours

/**
 * Combines neighbours like github.com does: label changes, assignments and mentions by the same person, and commits.
 * Use it just before showing the timeline and keep the original list for loading more.
 */
fun List<TimelineEntry>.grouped(): List<TimelineEntry> = fold(mutableListOf()) { result, entry ->
    val merged = result.lastOrNull()?.mergedWith(entry)
    if (merged != null) result[result.lastIndex] = merged else result += entry
    result
}

private fun TimelineEntry.mergedWith(next: TimelineEntry): TimelineEntry? = when {
    this is TimelineEntry.Commits && next is TimelineEntry.Commits -> copy(commits = commits + next.commits)
    this is TimelineEntry.Event && next is TimelineEntry.Event && belongsTo(next) ->
        if (isMerge && next.isClosing) this else change.mergedWith(next.change)?.let { copy(change = it) }
    else -> null
}

private val TimelineEntry.Event.isMerge
    get() = change is TimelineChange.Other && change.icon == Octicons.GitMerge16 && change.tone == EventTone.Done

/** Merging also closes the pull request, which isn't worth a second line. */
private val TimelineEntry.Event.isClosing
    get() = change is TimelineChange.Other && change.icon == Octicons.GitPullRequestClosed16

private fun TimelineEntry.Event.belongsTo(next: TimelineEntry.Event) =
    actor?.login == next.actor?.login && next.createdAt - createdAt <= GROUP_WINDOW

private fun TimelineChange.mergedWith(next: TimelineChange): TimelineChange? = when {
    this is TimelineChange.Labels && next is TimelineChange.Labels -> {
        val (added, removed) = combine(added, removed, next.added, next.removed) { it.name }
        TimelineChange.Labels(added, removed)
    }
    this is TimelineChange.Assignees && next is TimelineChange.Assignees -> {
        val (added, removed) = combine(added, removed, next.added, next.removed) { it.login }
        TimelineChange.Assignees(added, removed)
    }
    this is TimelineChange.ReviewRequests && next is TimelineChange.ReviewRequests -> {
        val (added, removed) = combine(added, removed, next.added, next.removed) { it.login }
        TimelineChange.ReviewRequests(added, removed)
    }
    this is TimelineChange.Mentions && next is TimelineChange.Mentions ->
        TimelineChange.Mentions((subjects + next.subjects).distinctBy { it.id })
    this is TimelineChange.CommitMentions && next is TimelineChange.CommitMentions ->
        TimelineChange.CommitMentions((commits + next.commits).distinctBy { it.oid })
    else -> null
}

private fun <T> combine(
    added: List<T>,
    removed: List<T>,
    nextAdded: List<T>,
    nextRemoved: List<T>,
    key: (T) -> String,
): Pair<List<T>, List<T>> =
    (added + nextAdded).distinctBy(key) to (removed + nextRemoved).distinctBy(key)
