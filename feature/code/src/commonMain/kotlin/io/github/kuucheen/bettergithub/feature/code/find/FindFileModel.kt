package io.github.kuucheen.bettergithub.feature.code.find

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.shared.encodeSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

private const val MOST_RESULTS = 100
private const val MOST_RECENT = 12

@Serializable
data class TreeResponse(val tree: List<TreeItem> = emptyList(), val truncated: Boolean = false) {
    @Serializable
    data class TreeItem(val path: String, val type: String)
}

/** All files of a repository. GitHub leaves some out of very large ones, which makes the list [incomplete]. */
class FileList(val paths: List<String>, val incomplete: Boolean)

/** Remembers which files of [repo] were opened, for the start of the file search. */
fun RecentStore.addFile(repo: RepoId, path: String) = add(recentFiles(repo), path, MOST_RECENT)

private fun recentFiles(repo: RepoId) = "files:$repo"

class FindFileModel(repo: RepoId, ref: String?, github: GitHubClient, recents: RecentStore) : ScreenModel() {
    val query = MutableStateFlow("")

    val files: Loader<FileList> = loader {
        github.cachedGet<TreeResponse>("repos/$repo/git/trees/${(ref ?: "HEAD").encodeSegment()}", "recursive" to 1).map { cached ->
            val (tree, truncated) = cached.value
            Cached(FileList(tree.filter { it.type == "blob" }.map { it.path }, truncated), cached.isFresh)
        }
    }

    /** Null until the files are loaded. */
    val results: StateFlow<List<PathMatch>?> = combine(files.state, query) { state, query -> state.valueOrNull?.paths to query.trim() }
        .mapLatest { (paths, query) ->
            paths?.let { if (query.isEmpty()) emptyList() else findPaths(it, query, MOST_RESULTS) }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val recent: StateFlow<List<String>> = recents.observe(recentFiles(repo))
}
