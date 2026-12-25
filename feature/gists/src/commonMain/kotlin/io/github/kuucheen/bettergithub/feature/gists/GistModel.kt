package io.github.kuucheen.bettergithub.feature.gists

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistForksQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistRevisionQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistStargazersQuery
import io.github.kuucheen.bettergithub.feature.gists.graphql.StarGistMutation
import io.github.kuucheen.bettergithub.feature.gists.graphql.UnstarGistMutation
import io.github.kuucheen.bettergithub.feature.gists.graphql.fragment.RevisionFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlin.time.Instant

data class GistRevision(
    val version: String,
    val author: UserSummary?,
    val committedAt: Instant,
    val additions: Int,
    val deletions: Int,
)

data class GistFork(val name: String, val owner: GistOwner, val createdAt: Instant? = null)

@Serializable
private data class OwnerResponse(val login: String, val avatarUrl: String)

@Serializable
private data class RevisionResponse(
    val version: String,
    val committedAt: Instant,
    val user: OwnerResponse? = null,
    val changeStatus: ChangeStatus = ChangeStatus(),
) {
    @Serializable
    data class ChangeStatus(val additions: Int = 0, val deletions: Int = 0)
}

@Serializable
private data class GistResponse(val id: String, val owner: OwnerResponse? = null, val forkOf: GistResponse? = null)

/** One gist with everything on its tabs except the comments, which have their own [GistCommentsModel]. */
class GistModel(
    private val name: String,
    private val github: GitHubClient,
    private val downloads: FileActions,
    private val changes: GistChanges,
) : ScreenModel() {
    val gist: Loader<GistDetails> = loader {
        github.cachedQuery(GistQuery(name)).map { cached ->
            val viewer = cached.value.viewer
            Cached((viewer.gist ?: throw GitHubException.NotFound()).toDetails(viewer.login), cached.isFresh)
        }
    }

    /** The gist a fork was made from. GraphQL doesn't know it. */
    val forkedFrom: Loader<GistFork?> = freshLoader {
        github.get<GistResponse>("/gists/$name").forkOf?.let {
            GistFork(it.id, it.owner?.let { owner -> GistOwner(owner.login, owner.avatarUrl) } ?: anonymousOwner)
        }
    }

    val revisions: Pager<GistRevision> = pager(GistRevision::version) { cursor ->
        github.getPage<RevisionResponse>("/gists/$name/commits", cursor).map { it.toRevision() }
    }

    val forks: Pager<GistFork> = pager(GistFork::name) { cursor ->
        val page = github.query(GistForksQuery(name, cursor)).viewer.gist?.forks ?: throw GitHubException.NotFound()
        Page(
            items = page.nodes.orEmpty().mapNotNull { fork ->
                fork?.owner?.let { GistFork(fork.name, GistOwner(it.login, it.avatarUrl), fork.createdAt) }
            },
            nextCursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            totalCount = page.totalCount,
        )
    }

    val stargazers: Pager<UserSummary> = pager(UserSummary::login) { cursor ->
        val page = github.query(GistStargazersQuery(name, cursor)).viewer.gist?.stargazers ?: throw GitHubException.NotFound()
        Page(
            items = page.nodes.orEmpty().filterNotNull().map { UserSummary(it.login, it.name, it.avatarUrl, it.bio) },
            nextCursor = page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            totalCount = page.totalCount,
        )
    }

    private val texts = mutableMapOf<GistFile, Loader<String>>()
    private val documents = mutableMapOf<GistFile, Loader<String>>()
    private val diffs = mutableMapOf<String, Loader<List<DiffFile>>>()

    init {
        viewModelScope.launch {
            changes.flow.collect { change ->
                if (change == GistChange.Saved) {
                    gist.refresh()
                    revisions.refresh()
                }
            }
        }
    }

    /** The complete text of [file], which GraphQL cuts off after a megabyte. */
    fun textOf(file: GistFile): Loader<String> = texts.getOrPut(file) { freshLoader { fullText(file) } }

    /** [file] as HTML, for Markdown. */
    fun documentOf(file: GistFile): Loader<String> = documents.getOrPut(file) { freshLoader { github.renderMarkdown(fullText(file)) } }

    /** What changed in [revision] compared to the one before it. */
    fun diffOf(revision: GistRevision): Loader<List<DiffFile>> = diffs.getOrPut(revision.version) {
        freshLoader {
            val parent = versionBefore(revision)
            val data = github.query(GistRevisionQuery(name, revision.version, parent, parent != null))
            val gist = data.viewer.gist ?: throw GitHubException.NotFound()
            compareRevisions(
                old = gist.parentFiles.orEmpty().mapNotNull { it?.revisionFile?.toVersion() },
                new = gist.files.orEmpty().mapNotNull { it?.revisionFile?.toVersion() },
            )
        }
    }

    fun toggleStar() {
        val current = gist.state.value.valueOrNull ?: return
        val starring = !current.hasStarred
        fun apply(starred: Boolean) {
            gist.update { it.copy(hasStarred = starred, stars = it.stars + if (starred) 1 else -1) }
            changes.publish(GistChange.Starred(name, starred))
        }
        if (STAR in running.value) return
        apply(starring)
        action(STAR, onError = { apply(!starring) }) {
            github.mutate(if (starring) StarGistMutation(current.nodeId) else UnstarGistMutation(current.nodeId))
        }
    }

    fun fork(onForked: (name: String) -> Unit) = action(FORK) {
        val fork = github.post<GistResponse>("/gists/$name/forks")
        changes.publish(GistChange.Saved)
        if (viewModelScope.isActive) onForked(fork.id)
    }

    fun delete(onDeleted: () -> Unit) = action(DELETE) {
        github.delete("/gists/$name")
        changes.publish(GistChange.Deleted(name))
        if (viewModelScope.isActive) onDeleted()
    }

    /** Hands the complete text of [file] to [use], loading the rest first if necessary. */
    fun withFullText(file: GistFile, use: (String) -> Unit) = action("text:${file.name}") { use(fullText(file)) }

    fun download(file: GistFile) {
        downloads.download(file.rawUrl, file.name)
        showMessage("Downloading ${file.name}")
    }

    fun downloadAll(gist: GistDetails) {
        downloads.download("${gist.webUrl}/archive/HEAD.zip", "$name.zip")
        showMessage("Downloading $name.zip")
    }

    private suspend fun fullText(file: GistFile): String =
        file.text?.takeUnless { file.isTruncated } ?: github.getText(file.rawUrl)

    private suspend fun versionBefore(revision: GistRevision): String? {
        val state = revisions.state.value
        val index = state.items.indexOfFirst { it.version == revision.version }
        // The last revision of a page is followed by the first one of the next page.
        if (index == state.items.lastIndex && !state.endReached) {
            revisions.loadMore()
            revisions.state.first { !it.loading }.error?.let { throw it }
        }
        return revisions.state.value.items.getOrNull(index + 1)?.version
    }

    companion object {
        const val STAR = "star"
        const val FORK = "fork"
        const val DELETE = "delete"
    }
}

private fun RevisionResponse.toRevision() = GistRevision(
    version = version,
    author = user?.let { UserSummary(it.login, null, it.avatarUrl) },
    committedAt = committedAt,
    additions = changeStatus.additions,
    deletions = changeStatus.deletions,
)

private fun RevisionFile.toVersion() = FileVersion(name.orEmpty(), text.takeUnless { isTruncated })
