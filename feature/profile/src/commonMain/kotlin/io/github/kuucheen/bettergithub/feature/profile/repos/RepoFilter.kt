package io.github.kuucheen.bettergithub.feature.profile.repos

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryOrderField

/** What the "Type" menu of a repository list offers. [qualifier] is the same thing in GitHub's search syntax. */
enum class RepoType(val title: String, val qualifier: String, val needsSearch: Boolean = false) {
    All("All", "fork:true"),
    Public("Public", "fork:true is:public"),
    Private("Private", "fork:true is:private"),
    Sources("Sources", "fork:false"),
    Forks("Forks", "fork:only"),
    Archived("Archived", "fork:true archived:true"),
    Mirrors("Mirrors", "fork:true mirror:true", needsSearch = true),
    Templates("Templates", "fork:true template:true", needsSearch = true),
}

enum class RepoSort(val title: String, val field: RepositoryOrderField, val direction: OrderDirection, val qualifier: String?) {
    Updated("Last updated", RepositoryOrderField.PUSHED_AT, OrderDirection.DESC, "sort:updated-desc"),
    Name("Name", RepositoryOrderField.NAME, OrderDirection.ASC, null),
    Stars("Stars", RepositoryOrderField.STARGAZERS, OrderDirection.DESC, "sort:stars-desc"),
}

@Immutable
data class RepoFilter(
    val query: String = "",
    val type: RepoType = RepoType.All,
    val language: String? = null,
    val sort: RepoSort = RepoSort.Updated,
) {
    /** The plain list knows neither names nor languages, so these need GitHub's search, which in turn can't sort by name. */
    val needsSearch: Boolean get() = query.isNotBlank() || language != null || type.needsSearch

    val isActive: Boolean get() = needsSearch || type != RepoType.All

    fun searchQuery(owner: String): String = listOfNotNull(
        query.trim().ifEmpty { null }?.let { "$it in:name,description" },
        "user:$owner",
        type.qualifier,
        language?.let { "language:\"$it\"" },
        sort.qualifier,
    ).joinToString(" ")
}
