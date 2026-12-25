package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileResponse
import io.github.kuucheen.bettergithub.core.code.DiffSide
import io.github.kuucheen.bettergithub.core.code.contains
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileViewedState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.MarkFileViewedMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullViewedFilesQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.UnmarkFileViewedMutation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Which changes the "Files changed" tab shows. Comments and viewed files only belong to [All]. */
@Immutable
sealed interface DiffVersion {
    data object All : DiffVersion

    /** Everything pushed after the user's last review, which was about the commit [lastSeen]. */
    data class SinceReview(val lastSeen: String, val head: String) : DiffVersion

    data class SingleCommit(val sha: String, val headline: String) : DiffVersion
}

@Serializable
private class ChangesResponse(val files: List<DiffFileResponse> = emptyList())

/** The changed files of a pull request. */
class FilesModel(
    private val repo: RepoId,
    private val number: Int,
    private val github: GitHubClient,
    settings: AppSettings,
) : ScreenModel() {
    private val loaders = mutableMapOf<DiffVersion, Loader<List<DiffFile>>>()

    private val _version = MutableStateFlow<DiffVersion>(DiffVersion.All)
    val version: StateFlow<DiffVersion> = _version.asStateFlow()

    val hideWhitespace: Preference<Boolean> = settings.diffIgnoreWhitespace

    /** Files whose content was looked at. Those that changed afterwards count as not viewed. */
    val viewed: Loader<Set<String>> = freshLoader { loadViewed() }

    private val _isLoadingMore = MutableStateFlow(false)

    /** True while files of [DiffVersion.All] or of a commit are still missing at the end of the list. */
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    fun files(version: DiffVersion): Loader<List<DiffFile>> = loaders.getOrPut(version) {
        when (version) {
            DiffVersion.All -> loader { allPages("/repos/$repo/pulls/$number/files", itemsKey = null) }
            is DiffVersion.SinceReview -> freshLoader { compare(version) }
            is DiffVersion.SingleCommit -> loader { allPages("/repos/$repo/commits/${version.sha}", itemsKey = "files") }
        }
    }

    fun show(version: DiffVersion) {
        _version.value = version
    }

    /** Loads page after page, so that the first files appear before the last ones have arrived. */
    private fun allPages(path: String, itemsKey: String?): Flow<Cached<List<DiffFile>>> = flow {
        _isLoadingMore.value = true
        try {
            var files = emptyList<DiffFile>()
            var cursor: String? = "1"
            while (cursor != null) {
                val page = github.getPage<DiffFileResponse>(path, cursor, itemsKey = itemsKey, perPage = 100)
                // Pages overlap when somebody pushes while they are loading.
                files = (files + page.items.map { it.toDiffFile() }.prepared()).distinctBy { it.path }
                emit(Cached(files, isFresh = true))
                cursor = page.nextCursor
            }
            _isLoadingMore.value = false
        } catch (e: GitHubException) {
            _isLoadingMore.value = false
            throw e
        }
    }

    /** GitHub lists all files of a comparison, at most 300, on its first page. */
    private suspend fun compare(version: DiffVersion.SinceReview): List<DiffFile> =
        github.get<ChangesResponse>("/repos/$repo/compare/${version.lastSeen}...${version.head}", "per_page" to 100)
            .files.map { it.toDiffFile() }.prepared()

    /** Files parse their patch on first use. Doing that here keeps the list from stuttering. */
    private suspend fun List<DiffFile>.prepared(): List<DiffFile> = withContext(Dispatchers.Default) {
        onEach { it.contains(DiffSide.Right, 1) }
    }

    private suspend fun loadViewed(): Set<String> {
        val viewed = mutableSetOf<String>()
        var cursor: String? = null
        while (true) {
            val pull = github.query(PullViewedFilesQuery(repo.owner, repo.name, number, cursor)).repository?.pullRequest
            val files = pull?.files ?: return viewed
            files.nodes.orEmpty().filter { it?.viewerViewedState == FileViewedState.VIEWED }.mapNotNullTo(viewed) { it?.path }
            cursor = files.pageInfo.endCursor.takeIf { files.pageInfo.hasNextPage } ?: return viewed
        }
    }

    fun setViewed(pullId: String, path: String, isViewed: Boolean) {
        val set = { value: Boolean -> viewed.update { if (value) it + path else it - path } }
        set(isViewed)
        action("viewed:$path", onError = { set(!isViewed) }) {
            github.mutate(if (isViewed) MarkFileViewedMutation(pullId, path) else UnmarkFileViewedMutation(pullId, path))
        }
    }

    /** Loads the files of the whole pull request again if anybody has looked at them yet. */
    fun refreshLoaded() {
        val all = loaders[DiffVersion.All] ?: return
        all.refresh()
        viewed.refresh()
    }

    fun refresh() {
        files(version.value).refresh()
        viewed.refresh()
    }
}
