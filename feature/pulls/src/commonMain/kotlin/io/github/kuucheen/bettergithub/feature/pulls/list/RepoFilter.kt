package io.github.kuucheen.bettergithub.feature.pulls.list

import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.network.graphql.type.Assignee
import io.github.kuucheen.bettergithub.core.network.graphql.type.Milestone
import io.github.kuucheen.bettergithub.core.network.graphql.type.Project

/** The filters whose choices come from the repository, as in the bar above the list on github.com. */
enum class RepoFilter(val title: String, val qualifier: String, val noneTitle: String?, val multiSelect: Boolean = false) {
    Author("Author", "author", null),
    Label("Label", "label", "Unlabeled", multiSelect = true),
    Project("Projects", "project", "No project"),
    Milestone("Milestones", "milestone", "No milestone"),
    Assignee("Assignee", "assignee", "Assigned to nobody"),
}

/** A choice in one of these filters. An empty [value] stands for pull requests without a label, milestone and so on. */
data class RepoFilterChoice(
    val value: String,
    val title: String,
    val avatarUrl: String? = null,
    val color: String? = null,
    val description: String? = null,
)

/** The values of [filter] in this query. */
fun SearchQuery.chosen(filter: RepoFilter): Set<String> =
    values(filter.qualifier).toSet() + if ("no:${filter.qualifier}" in this) setOf("") else emptySet()

/** Exchanges the values of [filter]. */
fun SearchQuery.choose(filter: RepoFilter, values: Set<String>): SearchQuery {
    val none = "no:${filter.qualifier}"
    val cleared = with(filter.qualifier, values.filter { it.isNotEmpty() }).without(none)
    return if ("" in values) cleared + none else cleared
}
