package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.repo.graphql.AddStarMutation
import io.github.kuucheen.bettergithub.feature.repo.graphql.ForkStatusQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RemoveStarMutation
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RootFolderQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.UpdateSubscriptionMutation
import io.github.kuucheen.bettergithub.feature.repo.mapValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** A branch or tag. */
data class RepoRef(val name: String, val isTag: Boolean = false) {
    val qualifiedName: String get() = if (isTag) "refs/tags/$name" else "refs/heads/$name"
}

@Serializable
data class Contributor(val login: String, val avatarUrl: String, val contributions: Int = 0)

@Serializable
private data class SyncResult(val message: String? = null)

/** How far a fork has moved away from [upstream], and the commit it would be reset to. */
data class ForkStatus(val upstream: RepoId, val upstreamBranch: String, val upstreamOid: String, val ahead: Int, val behind: Int)

class RepoModel(
    private val repo: RepoId,
    private val github: GitHubClient,
    private val recent: RecentStore,
    private val files: FileActions,
) : ScreenModel() {
    val overview: Loader<RepoOverviewQuery.Repository> = loader {
        github.cachedQuery(RepoOverviewQuery(repo.owner, repo.name)).mapValue { data ->
            val repository = data.repository ?: throw GitHubException.NotFound()
            recent.add(RecentStore.REPOSITORIES, "${repository.id()}")
            repository
        }
    }

    val details: Loader<RepoDetailsQuery.Repository> = loader {
        github.cachedQuery(RepoDetailsQuery(repo.owner, repo.name)).mapValue { it.repository ?: throw GitHubException.NotFound() }
    }

    /** The first hundred people by number of commits. */
    val contributors: Loader<List<Contributor>> = loader {
        github.cachedGet<List<Contributor>>("/repos/$repo/contributors", "per_page" to MAX_CONTRIBUTORS)
    }

    val favorites: StateFlow<List<String>> = recent.observe(RecentStore.FAVORITES)

    private val _ref = MutableStateFlow<RepoRef?>(null)

    /** The branch or tag the user picked. Null means the default branch. */
    val ref: StateFlow<RepoRef?> = _ref.asStateFlow()

    private val folders = mutableMapOf<RepoRef?, Loader<RootFolderQuery.OnCommit>>()
    private val documents = mutableMapOf<Pair<RepoDocument, RepoRef?>, Loader<RenderedDocument?>>()
    private val forks = mutableMapOf<String, Loader<ForkStatus?>>()

    /** Differs from [repo] after the repository was renamed or transferred. */
    private val currentRepo: RepoId get() = overview.state.value.valueOrNull?.id() ?: repo

    init {
        // Parts of the page that come one after another would make it jump.
        details.prepare()
        folder(null).prepare()
    }

    /**
     * Files may have been changed on another screen, so this is called whenever the start page is shown again.
     * The documents follow when there is a new commit.
     */
    fun checkForCommits() {
        val folder = folders[ref.value] ?: return
        val before = folder.state.value.valueOrNull ?: return
        viewModelScope.launch {
            folder.reload()
            if (folder.state.value.valueOrNull?.oid != before.oid) documents.forEach { (key, document) -> if (key.first.followsRef) document.refresh() }
        }
    }

    fun show(ref: RepoRef?) {
        _ref.value = ref
    }

    fun folder(ref: RepoRef?): Loader<RootFolderQuery.OnCommit> = folders.getOrPut(ref) {
        loader {
            // Annotated tags point to an object of their own; this follows them to the commit.
            val commit = "${ref?.qualifiedName ?: "HEAD"}^{commit}"
            github.cachedQuery(RootFolderQuery(repo.owner, repo.name, commit)).mapValue {
                it.repository?.`object`?.onCommit ?: throw GitHubException.NotFound()
            }
        }
    }

    /** Loads null when there is no such file, for example no README. */
    fun document(document: RepoDocument, ref: RepoRef?): Loader<RenderedDocument?> {
        val version = ref.takeIf { document.followsRef }
        return documents.getOrPut(document to version) {
            freshLoader {
                try {
                    renderedDocument(github.getText(document.endpoint, "ref" to version?.qualifiedName, accept = GitHubClient.ACCEPT_HTML))
                } catch (_: GitHubException.NotFound) {
                    null
                }
            }
        }
    }

    /** Compares [branch] of this fork with the branch of the same name in [upstream], or else with its default branch. */
    fun forkStatus(branch: String, upstream: RepoId, upstreamDefault: String): Loader<ForkStatus?> = forks.getOrPut(branch) {
        freshLoader { compare(branch, upstream, branch) ?: if (branch != upstreamDefault) compare(
            branch, upstream, upstreamDefault,
        ) else null }
    }

    private suspend fun compare(branch: String, upstream: RepoId, upstreamBranch: String): ForkStatus? {
        val head = "${currentRepo.owner}:$branch"
        val query = ForkStatusQuery(upstream.owner, upstream.name, RepoRef(upstreamBranch).qualifiedName, head)
        val target = github.query(query).repository?.ref ?: return null
        val comparison = target.compare ?: return null
        return ForkStatus(upstream, upstreamBranch, target.target?.oid ?: return null, comparison.aheadBy, comparison.behindBy)
    }

    fun refresh() {
        overview.refresh()
        details.refresh()
        contributors.refresh()
        folders[ref.value]?.refresh()
        forks.values.forEach { it.refresh() }
        documents.values.forEach { it.refresh() }
    }

    fun toggleStar() {
        val current = overview.state.value.valueOrNull ?: return
        if (STAR in running.value) return
        setStarred(!current.viewerHasStarred)
        action(STAR, onError = { setStarred(current.viewerHasStarred) }) {
            if (current.viewerHasStarred) github.mutate(RemoveStarMutation(current.id)) else github.mutate(AddStarMutation(current.id))
        }
    }

    /** Also called after adding the repository to a list, which stars it. */
    fun setStarred(starred: Boolean) = overview.update {
        if (it.viewerHasStarred == starred) it else it.copy(
            viewerHasStarred = starred, stargazerCount = it.stargazerCount + if (starred) 1 else -1,
        )
    }

    fun watch(state: SubscriptionState) {
        val current = overview.state.value.valueOrNull ?: return
        if (WATCH in running.value || current.viewerSubscription == state) return
        setSubscription(state)
        action(
            WATCH, onError = { setSubscription(current.viewerSubscription) },
        ) { github.mutate(UpdateSubscriptionMutation(current.id, state)) }
    }

    private fun setSubscription(state: SubscriptionState?) = overview.update {
        fun watchers(state: SubscriptionState?) = if (state == SubscriptionState.SUBSCRIBED) 1 else 0
        val change = watchers(state) - watchers(it.viewerSubscription)
        it.copy(viewerSubscription = state, watchers = it.watchers.copy(totalCount = it.watchers.totalCount + change))
    }

    fun toggleFavorite(repo: RepoId) {
        if ("$repo" in favorites.value) recent.remove(RecentStore.FAVORITES, "$repo") else recent.add(
            RecentStore.FAVORITES, "$repo", MAX_FAVORITES,
        )
    }

    /** Brings new commits from upstream into [branch], like "Update branch" on github.com. */
    fun syncFork(branch: String) {
        action(SYNC) {
            val result = github.post<SyncResult>("/repos/$repo/merge-upstream", jsonBody("branch" to branch))
            showMessage(result.message ?: "Branch updated")
            reloadBranch(branch)
        }
    }

    /** Throws away the commits upstream doesn't have by moving [branch] to upstream's last commit. */
    fun discardCommits(branch: String, status: ForkStatus) {
        action(SYNC) {
            if (compare(branch, status.upstream, status.upstreamBranch)?.ahead != status.ahead) {
                forks[branch]?.refresh()
                throw GitHubException.Conflict("$branch got other commits in the meantime. Look at them before you discard them.")
            }
            github.patch<Unit>("/repos/$repo/git/refs/heads/${branch.encodePath()}", jsonBody("sha" to status.upstreamOid, "force" to true))
            showMessage("Branch now matches ${status.upstream}:${status.upstreamBranch}")
            reloadBranch(branch)
        }
    }

    private suspend fun reloadBranch(branch: String) {
        folders.forEach { (ref, folder) -> if (ref == null || ref.name == branch) folder.refresh() }
        documents.forEach { (key, document) -> if (key.first.followsRef) document.refresh() }
        forks[branch]?.reload()
    }

    fun downloadZip(branch: String) {
        val name = "${currentRepo.name}-${branch.replace('/', '-')}.zip"
        files.download("${github.host.apiUrl}/repos/$repo/zipball/${branch.encodePath()}", name)
        showMessage("Downloading $name")
    }

    companion object {
        const val MAX_CONTRIBUTORS = 100
        const val STAR = "star"
        const val WATCH = "watch"
        const val SYNC = "sync"
        private const val MAX_FAVORITES = 50
    }
}

/** The current name, which differs from the one asked for after a repository was renamed or transferred. */
internal fun RepoOverviewQuery.Repository.id() = RepoId(owner.login, name)
