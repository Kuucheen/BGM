package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.branches.of
import io.github.kuucheen.bettergithub.feature.code.graphql.FolderQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.LastChangesQuery
import io.github.kuucheen.bettergithub.feature.code.push.FileEdit
import io.github.kuucheen.bettergithub.feature.code.shared.BatchLoader
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import io.github.kuucheen.bettergithub.feature.code.shared.joinPath
import io.github.kuucheen.bettergithub.feature.code.shared.settled
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.io.IOException

private const val PATHS_PER_QUERY = 10

/** The limit of github.com for files added in the browser. */
private const val LARGEST_UPLOAD = 25_000_000L

class TreeModel(
    start: Location,
    private val github: GitHubClient,
    private val resolver: RefResolver,
    changes: RepoChanges,
) : ScreenModel() {
    private val repo = start.repo

    val folder: Loader<Folder> = loader { resolver.locate(start, ::load) }

    val readme: Loader<Readme?> = freshLoader { loadReadme(folder.settled().first()) }

    private val _uploads = MutableStateFlow<List<FileEdit>>(emptyList())

    /** Chosen files that wait for a commit message. The screen would lose them when the phone is turned. */
    val uploads: StateFlow<List<FileEdit>> = _uploads.asStateFlow()

    /** The last commit of every entry, by path. */
    val lastChanges = BatchLoader(viewModelScope, PATHS_PER_QUERY, ::loadLastChanges)

    private var commit = ""

    init {
        changes.of(repo).onEach { folder.refresh() }.launchIn(viewModelScope)
        folder.settled().distinctUntilChangedBy { it.commit }.drop(1).onEach { readme.refresh() }.launchIn(viewModelScope)
    }

    /** Reads [files] of the device to add them to the folder at [path]. */
    fun prepareUploads(files: List<PlatformFile>, path: String) = action("read") {
        _uploads.value = try {
            if (files.sumOf { it.size() } > LARGEST_UPLOAD) {
                throw GitHubException.Validation("Files can have up to ${formatBytes(LARGEST_UPLOAD)} altogether. Use Git for bigger ones.")
            }
            files.map { FileEdit(joinPath(path, it.name), it.readBytes()) }
        } catch (e: IOException) {
            throw GitHubException.Unexpected("The files can't be read any more. Choose them again.", e)
        }
    }

    fun forgetUploads() {
        _uploads.value = emptyList()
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
            Readme(Regex("data-path=\"([^\"]*)\"").find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.replace("&#39;", "'") ?: "README", html)
        } catch (_: GitHubException.NotFound) {
            null
        }
    }
}
