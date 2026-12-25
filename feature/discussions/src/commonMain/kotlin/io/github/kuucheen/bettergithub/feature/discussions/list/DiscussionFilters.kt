package io.github.kuucheen.bettergithub.feature.discussions.list

import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** What github.com offers in the "Filter" menu above discussions. [term] is the same in GitHub's search syntax. */
enum class DiscussionStatus(val title: String, val term: String?) {
    Open("Open", "is:open"),
    Closed("Closed", "is:closed"),
    Locked("Locked", "is:locked"),
    Unlocked("Unlocked", "is:unlocked"),
    Answered("Answered", "is:answered"),
    Unanswered("Unanswered", "is:unanswered"),
    All("All", null),
}

/** The orders github.com offers. "Top" can be limited to discussions that were started [within] some time. */
enum class DiscussionSort(val title: String, val term: String, val within: Duration? = null) {
    Activity("Latest activity", "sort:updated-desc"),
    Created("Date created", "sort:date_created"),
    TopDay("Top: Past day", "sort:top", 1.days),
    TopWeek("Top: Past week", "sort:top", 7.days),
    TopMonth("Top: Past month", "sort:top", 30.days),
    TopYear("Top: Past year", "sort:top", 365.days),
    Top("Top: All", "sort:top"),
}

/** The lists on github.com/discussions. */
enum class MyDiscussions(val title: String, val term: String) {
    Created("Created", "author:@me"),
    Commented("Commented", "commenter:@me"),
}

/** Which discussions a list shows. [text] is what the user typed and may contain anything GitHub's search understands. */
data class DiscussionFilters(
    val text: String = "",
    /** The slug of the category, as in links. */
    val category: String? = null,
    val status: DiscussionStatus = DiscussionStatus.Open,
    val labels: List<LabelUi> = emptyList(),
    /** A login, or `@me`. */
    val author: String? = null,
    val sort: DiscussionSort = DiscussionSort.Activity,
    val mine: MyDiscussions? = null,
) {
    /** True when only the kind of list and its order are chosen. */
    val isDefault: Boolean get() = this == cleared()

    fun cleared() = forMine(mine).copy(sort = sort)

    /** What is sent to GitHub, whose search wants the [categoryName] instead of the slug. */
    fun toSearch(repo: RepoId?, categoryName: String?, now: Instant = Clock.System.now()): String = listOfNotNull(
        repo?.let { "repo:$it" },
        mine?.term,
        status.term,
        categoryName?.let { "category:${quote(it)}" },
        author?.let { "author:$it" },
        *labels.map { "label:${quote(it.name)}" }.toTypedArray(),
        sort.within?.let { "created:>=${(now - it).toString().substringBefore('T')}" },
        sort.term,
        text.trim().ifEmpty { null },
    ).joinToString(" ")

    companion object {
        /** People want to find everything they wrote, while repositories start with what is open. */
        fun defaultStatus(mine: MyDiscussions?) = if (mine == null) DiscussionStatus.Open else DiscussionStatus.All

        fun forMine(mine: MyDiscussions?) = DiscussionFilters(mine = mine, status = defaultStatus(mine))

        private fun quote(value: String) = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
    }
}
