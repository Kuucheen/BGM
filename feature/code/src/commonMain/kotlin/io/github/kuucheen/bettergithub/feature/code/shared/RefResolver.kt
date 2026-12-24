package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.code.graphql.ResolveRefQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll

private const val CANDIDATES_PER_QUERY = 4

/**
 * Finds out where the branch name ends in addresses such as `/tree/feature/login/src`.
 *
 * Links arrive with `feature` as the ref and `login/src` as the path, because nothing in them says otherwise.
 */
class RefResolver(private val github: GitHubClient) {
    /** Loads what is at [location]. If GitHub finds nothing there, the ref and the path are divided differently. */
    fun <T> locate(location: Location, source: (Location) -> Flow<Cached<T>>): Flow<Cached<T>> =
        source(location).catch { error ->
            if (error !is GitHubException.NotFound) throw error
            emitAll(source(resolve(location) ?: throw error))
        }

    private suspend fun resolve(location: Location): Location? {
        for (candidates in otherDivisions(location).chunked(CANDIDATES_PER_QUERY)) {
            val (a, b, c, d) = List(CANDIDATES_PER_QUERY) { (candidates.getOrNull(it) ?: candidates.last()).commitExpression }
            val found = github.query(ResolveRefQuery(location.repo.owner, location.repo.name, a, b, c, d)).repository ?: return null
            val index = listOf(found.a?.oid, found.b?.oid, found.c?.oid, found.d?.oid).indexOfFirst { it != null }
            if (index >= 0) return candidates[index]
        }
        return null
    }
}

/** All other ways to divide [location] into a ref and a path, starting with the shortest ref. */
internal fun otherDivisions(location: Location): List<Location> {
    val ref = location.ref ?: return emptyList()
    val parts = location.path.split('/').filter { it.isNotEmpty() }
    return (1..parts.size).map { count ->
        val longerRef = (listOf(ref) + parts.take(count)).joinToString("/")
        location.copy(
            ref = longerRef.removePrefix("refs/heads/").removePrefix("refs/tags/"),
            path = parts.drop(count).joinToString("/"),
        )
    }
}
