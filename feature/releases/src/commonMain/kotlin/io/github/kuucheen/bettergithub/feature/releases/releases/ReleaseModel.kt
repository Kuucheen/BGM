package io.github.kuucheen.bettergithub.feature.releases.releases

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.releases.RefKind
import io.github.kuucheen.bettergithub.feature.releases.RefSearch
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import io.github.kuucheen.bettergithub.feature.releases.graphql.CommitsSinceReleaseQuery
import io.github.kuucheen.bettergithub.feature.releases.graphql.LatestReleaseQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** Commits that [branch] got after a release. */
data class CommitsSince(val branch: String, val count: Int)

/** A null [tag] stands for the latest release. */
class ReleaseModel(
    private val repo: RepoId,
    private val tag: String?,
    private val github: GitHubClient,
    private val files: FileActions,
    private val changes: ReleaseChanges,
) : ScreenModel() {
    /** Loads null when the tag exists without a release. */
    val release: Loader<ReleaseInfo?> = freshLoader {
        if (tag != null) github.findRelease(repo, tag) else latest()
    }

    val assets: Loader<ReleaseFiles> = freshLoader {
        val id = loadedRelease()?.databaseId ?: throw GitHubException.NotFound()
        github.get<ReleaseFiles>("/repos/$repo/releases/$id")
    }

    val commitsSince: Loader<CommitsSince?> = freshLoader {
        val tag = loadedRelease()?.takeIf { !it.isDraft }?.tag ?: return@freshLoader null
        val branch = github.query(CommitsSinceReleaseQuery(repo.owner, repo.name, "refs/tags/$tag")).repository?.defaultBranchRef
        branch?.compare?.let { CommitsSince(branch.name, it.behindBy) }
    }

    val tags = RefSearch(viewModelScope, repo, RefKind.Tag, github)

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    init {
        changes.of("$repo").onEach { if (!deleted.value) refresh() }.launchIn(viewModelScope)
    }

    private suspend fun latest(): ReleaseInfo {
        val latest = github.query(LatestReleaseQuery(repo.owner, repo.name)).repository?.latestRelease
        return latest?.releaseFields?.toInfo() ?: throw GitHubException.NotFound("This repository has no releases yet.")
    }

    private suspend fun loadedRelease(): ReleaseInfo? = 
        release.state.filterIsInstance<LoadState.Loaded<ReleaseInfo?>>().first { !it.refreshing }.value

    fun refresh() {
        release.refresh()
        assets.refresh()
        commitsSince.refresh()
    }

    fun toggleReaction(release: ReleaseInfo, reaction: Reaction) {
        if (REACT in running.value) return
        this.release.update { release.toggled(reaction) }
        action(REACT, onError = { this.release.update { release } }) { github.toggleReaction(release, reaction) }
    }

    fun delete(release: ReleaseInfo) {
        action(DELETE) {
            github.delete("/repos/$repo/releases/${release.databaseId}")
            _deleted.value = true
            changes.notify("$repo")
        }
    }

    /** Uses the API's address, because the one shown on github.com doesn't accept tokens for private repositories. */
    fun download(asset: Asset) {
        files.download("${github.host.apiUrl}/repos/$repo/releases/assets/${asset.id}", asset.name, accept = "application/octet-stream")
        showMessage("Downloading ${asset.name}")
    }

    fun downloadSource(tag: String, archive: SourceArchive) {
        val name = archive.fileName(repo, tag)
        files.download(archive.address(github.host.apiUrl, repo, tag), name)
        showMessage("Downloading $name")
    }

    companion object {
        const val DELETE = "delete"
        private const val REACT = "react"
    }
}

/** The archives GitHub makes of every tag. */
enum class SourceArchive(val title: String, private val endpoint: String, private val extension: String) {
    Zip("Source code (zip)", "zipball", "zip"),
    Tar("Source code (tar.gz)", "tarball", "tar.gz"),
    ;

    fun address(apiUrl: String, repo: RepoId, tag: String) = "$apiUrl/repos/$repo/$endpoint/refs/tags/${tag.encodePath()}"

    fun fileName(repo: RepoId, tag: String) = "${repo.name}-${tag.replace('/', '-').replace(Regex("^v(?=\\d)"), "")}.$extension"
}
