package io.github.kuucheen.bettergithub.feature.pulls.list

import kotlinx.coroutines.flow.fold

/** A choice in one of the filter menus: what the user reads and the terms it stands for. */
data class FilterOption(val title: String, val term: String)

/** The options of github.com's "Reviews" filter, in its order. */
val reviewOptions = listOf(
    FilterOption("No reviews", "review:none"),
    FilterOption("Review required", "review:required"),
    FilterOption("Approved review", "review:approved"),
    FilterOption("Changes requested", "review:changes_requested"),
    FilterOption("Reviewed by you", "reviewed-by:@me"),
    FilterOption("Not reviewed by you", "-reviewed-by:@me"),
    FilterOption("Awaiting review from you", "user-review-requested:@me"),
    FilterOption("Awaiting review from you or your team", "review-requested:@me"),
)

val draftOptions = listOf(FilterOption("Draft", "draft:true"), FilterOption("Ready for review", "draft:false"))

/** The options of github.com's "Checks" filter. */
val statusOptions = listOf(
    FilterOption("Success", "status:success"),
    FilterOption("Pending", "status:pending"),
    FilterOption("Failure", "status:failure"),
)

val sortOptions = listOf(
    FilterOption("Newest", "sort:created-desc"),
    FilterOption("Oldest", "sort:created-asc"),
    FilterOption("Most commented", "sort:comments-desc"),
    FilterOption("Least commented", "sort:comments-asc"),
    FilterOption("Recently updated", "sort:updated-desc"),
    FilterOption("Least recently updated", "sort:updated-asc"),
    FilterOption("Best match", "sort:relevance-desc"),
    FilterOption("Most reactions", "sort:reactions-desc"),
)

/** The option that is active in this query, if any. */
fun SearchQuery.selected(options: List<FilterOption>): FilterOption? = options.firstOrNull { it.term in this }

/** Exchanges whichever of the [options] is active by [option], or only removes it. */
fun SearchQuery.select(options: List<FilterOption>, option: FilterOption?): SearchQuery {
    val cleared = options.fold(this) { query, other -> query.without(other.term) }
    return if (option == null) cleared else cleared + option.term
}

/** Whether a query asks for open or closed pull requests; null when it doesn't care. */
val SearchQuery.isOpen: Boolean?
    get() = when {
        "is:open" in this || "state:open" in this -> true
        CLOSED_TERMS.any { it in this } -> false
        else -> null
    }

/** The same query for only open or only closed pull requests, for the two tabs above the list. */
fun SearchQuery.withOpen(open: Boolean): SearchQuery {
    val cleared = (CLOSED_TERMS + "is:open" + "state:open").fold(this) { query, term -> query.without(term) }
    return SearchQuery(listOf(if (open) "is:open" else "is:closed") + cleared.terms)
}

private val CLOSED_TERMS = listOf("is:closed", "state:closed", "is:merged", "is:unmerged")

/** What is sent to GitHub: only pull requests, newest first unless the user asked for something else. */
fun SearchQuery.forSearch(scope: String? = null): String {
    val type = "is:pr".takeIf { "is:pr" !in this && "type:pr" !in this }
    val sort = "sort:created-desc".takeIf { value("sort") == null && !hasText }
    return listOfNotNull(scope, type, toString().ifEmpty { null }, sort).joinToString(" ")
}
