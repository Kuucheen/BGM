package io.github.kuucheen.bettergithub.core.conversation

import com.apollographql.apollo.api.Query
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * GitHub rejects a whole query when it asks for projects and the token lacks the scope for them. Fragments that contain
 * projects therefore need the variable `$withProjects`, and these functions find out what to set it to:
 *
 * ```
 * loader { github.cachedQueryWithProjects { withProjects -> IssueQuery(…, withProjects) } }
 * pager(…) { cursor -> github.queryWithProjects { withProjects -> IssueTimelineQuery(…, cursor, withProjects) } }
 * ```
 */
suspend fun <D : Query.Data> GitHubClient.queryWithProjects(query: (withProjects: Boolean) -> Query<D>): D {
    if (!mayReadProjects) return query(query(false))
    return try {
        query(query(true))
    } catch (e: GitHubException.Forbidden) {
        if (!e.isAboutProjects) throw e
        query(query(false))
    }
}

/** Like `cachedQuery`, see [queryWithProjects]. */
fun <D : Query.Data> GitHubClient.cachedQueryWithProjects(query: (withProjects: Boolean) -> Query<D>): Flow<Cached<D>> = flow {
    if (mayReadProjects) {
        try {
            emitAll(cachedQuery(query(true)))
            return@flow
        } catch (e: GitHubException.Forbidden) {
            if (!e.isAboutProjects) throw e
        }
    }
    emitAll(cachedQuery(query(false)))
}

/** False when the token is known to lack the scope. Before the first request nothing is known yet. */
private val GitHubClient.mayReadProjects: Boolean
    get() = scopes.value?.let { PROJECT_SCOPE in it || READ_PROJECT_SCOPE in it } ?: true

private val GitHubException.Forbidden.isAboutProjects: Boolean
    get() = missingScopes.any { it == PROJECT_SCOPE || it == READ_PROJECT_SCOPE }

private const val PROJECT_SCOPE = "project"
private const val READ_PROJECT_SCOPE = "read:project"
