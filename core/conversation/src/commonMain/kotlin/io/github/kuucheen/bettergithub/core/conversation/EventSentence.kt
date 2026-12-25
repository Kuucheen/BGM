package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** What follows the name of the person, such as "added the **bug** label", in the words of github.com. */
internal fun TimelineEntry.Event.sentence(): List<EventText> = when (val change = change) {
    is TimelineChange.Labels -> eventText { labels(change) }
    is TimelineChange.Assignees -> eventText { assignees(change, actor) }
    is TimelineChange.ReviewRequests -> eventText { reviewRequests(change, actor) }
    is TimelineChange.Mentions -> eventText { text("mentioned this") }
    is TimelineChange.CommitMentions -> eventText {
        val count = change.commits.size
        text(if (count == 1) "added a commit that references this" else "added $count commits that reference this")
    }
    is TimelineChange.Other -> change.text
}

internal val TimelineChange.icon: ImageVector
    get() = when (this) {
        is TimelineChange.Labels -> Octicons.Tag16
        is TimelineChange.Assignees -> Octicons.Person16
        is TimelineChange.ReviewRequests -> Octicons.Eye16
        is TimelineChange.Mentions -> Octicons.CrossReference16
        is TimelineChange.CommitMentions -> Octicons.GitCommit16
        is TimelineChange.Other -> icon
    }

private fun EventTextBuilder.labels(change: TimelineChange.Labels) {
    if (change.added.isNotEmpty()) {
        text("added ")
        change.added.forEach { label(it.name, it.color); text(" ") }
    }
    if (change.removed.isNotEmpty()) {
        text(if (change.added.isEmpty()) "removed " else "and removed ")
        change.removed.forEach { label(it.name, it.color); text(" ") }
    }
    text(if (change.added.size + change.removed.size == 1) "label" else "labels")
}

private fun EventTextBuilder.assignees(change: TimelineChange.Assignees, actor: ActorUi?) {
    if (change.added.isNotEmpty()) {
        if (change.added.isOnly(actor)) {
            text("self-assigned this")
        } else {
            text("assigned ")
            list(change.added) { actor(it) }
        }
    }
    if (change.removed.isNotEmpty()) {
        if (change.added.isNotEmpty()) text(" and ")
        if (change.removed.isOnly(actor)) {
            text("removed their assignment")
        } else {
            text("unassigned ")
            list(change.removed) { actor(it) }
        }
    }
}

private fun EventTextBuilder.reviewRequests(change: TimelineChange.ReviewRequests, actor: ActorUi?) {
    if (change.added.isNotEmpty()) {
        if (change.added.isOnly(actor)) {
            text("self-requested a review")
        } else {
            text(if (change.added.size == 1) "requested a review from " else "requested reviews from ")
            list(change.added) { reviewer(it) }
        }
    }
    if (change.removed.isNotEmpty()) {
        if (change.added.isNotEmpty()) text(" and ")
        if (change.removed.isOnly(actor)) {
            text("removed their request for review")
        } else {
            text("removed the request for review from ")
            list(change.removed) { reviewer(it) }
        }
    }
}

/** GitHub doesn't tell who was asked when it is a team that the viewer can't see. */
private fun EventTextBuilder.reviewer(reviewer: ActorUi) = if (reviewer == ActorUi.Ghost) text("a team") else actor(reviewer)

/** The person all commits are from, or null when there are several or GitHub doesn't know them. */
internal fun List<CommitUi>.singleAuthor(): ActorUi? = map { it.author }.distinctBy { it?.login }.singleOrNull()

internal fun commitsSentence(commits: List<CommitUi>, hasAuthor: Boolean): List<EventText> = eventText {
    val count = plural(commits.size, "commit")
    text(if (hasAuthor) "added $count" else count)
}

/** Whether [actor] did this to themselves. Nothing can be said about that for deleted accounts, which all look the same. */
private fun List<ActorUi>.isOnly(actor: ActorUi?): Boolean =
    actor != null && actor != ActorUi.Ghost && singleOrNull()?.login == actor.login
