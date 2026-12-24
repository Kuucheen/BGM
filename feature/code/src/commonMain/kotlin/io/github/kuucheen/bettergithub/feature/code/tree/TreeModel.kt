package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.branches.of
import io.github.kuucheen.bettergithub.feature.code.graphql.FolderQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.LastChangesQuery
import io.github.kuucheen.bettergithub.feature.code.shared.BatchLoader
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import io.github.kuucheen.bettergithub.feature.code.shared.encodePath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach

private const val PATHS_PER_QUERY = 10

class TreeModel(
    start: Location,
    private val github: GitHubClient,
    private val resolver: RefResolver,
    changes: RepoChanges,
) : ScreenModel() {
    private val repo = start.repo

    val folder: Loader<Folder> = loader { resolver.locate(start, ::load) }

    val readme: Loader<Readme?> = freshLoader { loadReadme(folder.state.mapNotNull { it.valueOrNull }.first()) }

    /** The last commit of every entry, by path. */
    val lastChanges = BatchLoader(viewModelScope, PATHS_PER_QUERY, ::loadLastChanges)

    private var commit = ""

    init {
        changes.of(repo).onEach { refresh() }.launchIn(viewModelScope)
    }

    fun refresh() {
        folder.refresh()
        readme.refresh()
    }

    private fun load(location: Location): Flow<Cached<Folder>> {
        val query = FolderQuery(repo.owner, repo.name, location.commitExpression, location.objectExpression, location.path.ifEmpty { null })
        return github.cachedQuery(query).map { Cached(it.value.toFolder(location), it.isFresh) }.onEach { (folder) ->
            if (folder.commit != commit) lastChanges.clear()
            commit = folder.commit
        }
    }

    private suspend fun loadLastChanges(paths: List<String>): Map<String, LastChange> {
        val (first) = paths
        val p = List(PATHS_PER_QUERY) { paths.getOrElse(it) { first } }
        val query = LastChangesQuery(repo.owner, repo.name, commit, p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], p[9])
        val found = github.query(query).repository?.`object`?.onCommit ?: return emptyMap()
        val changes = with(found) {
            listOf(
                c0.lastChange, c1.lastChange, c2.lastChange, c3.lastChange, c4.lastChange,
                c5.lastChange, c6.lastChange, c7.lastChange, c8.lastChange, c9.lastChange,
            )
        }
        return paths.zip(changes).mapNotNull { (path, change) ->
            change.nodes?.firstOrNull()?.let { path to LastChange(it.messageHeadline, it.committedDate) }
        }.toMap()
    }

    private suspend fun loadReadme(folder: Folder): Readme? {
        val path = folder.location.path
        val mayExist = path.isEmpty() ||
            folder.entries.any { it.kind != EntryKind.Folder && it.name.startsWith("readme", ignoreCase = true) }
        if (folder.isEmptyRepository || !mayExist) return null
        return try {
            val html = github.getText(
                "repos/$repo/readme/${path.encodePath()}".trimEnd('/'),
                "ref" to folder.commit,
                accept = GitHubClient.ACCEPT_HTML,
            )
            Readme(Regex("data-path=\"([^\"]*)\"").find(html)?.groupValues?.get(1) ?: "README", html)
        } catch (_: GitHubException.NotFound) {
            null
        }
    }
}
