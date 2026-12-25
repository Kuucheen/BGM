package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.search.graphql.CollectionsQuery

/** A page of github.com/collections. [links] are entries that are not repositories. */
@Immutable
data class RepositoryCollection(
    val name: String,
    val title: String,
    val description: String,
    val repositories: List<RepoId>,
    val links: List<String>,
)

fun CollectionsQuery.Data.toCollections(): List<RepositoryCollection> =
    repository?.`object`?.onTree?.entries.orEmpty().mapNotNull { folder ->
        val page = folder.`object`?.onTree?.entries.orEmpty().firstOrNull { it.name == "index.md" }
        page?.`object`?.onBlob?.text?.let { collectionOf(folder.name, ExploreDocument.parse(it)) }
    }

internal fun collectionOf(name: String, page: ExploreDocument): RepositoryCollection? {
    val (links, repositories) = page.items.partition { "://" in it }
    if (page.items.isEmpty()) return null
    return RepositoryCollection(name, page.title ?: name, page.plainText, repositories.mapNotNull(RepoId::parse), links.distinct())
}

/** Starts with another entry every day, so that sooner or later people see all of them. */
internal fun <T> List<T>.rotated(day: Int): List<T> = if (isEmpty()) this else drop(day % size) + take(day % size)
