package io.github.kuucheen.bettergithub.feature.code.commit

import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileResponse
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.Reaction
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.toggled
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitDetailQuery
import kotlinx.coroutines.flow.map

class CommitModel(private val repo: RepoId, private val sha: String, private val github: GitHubClient) : ScreenModel() {
    private val store = CommitCommentStore(repo, github)

    val commit: Loader<CommitDetail> = loader {
        github.cachedQuery(CommitDetailQuery(repo.owner, repo.name, "$sha^{commit}")).map { Cached(it.value.toDetail(), it.isFresh) }
    }

    val files: Pager<DiffFile> = pager(DiffFile::path) { cursor ->
        val page = github.getPage<DiffFileResponse>("repos/$repo/commits/$sha", cursor, itemsKey = "files", perPage = 100)
        Page(page.items.map { it.toDiffFile() }, page.nextCursor)
    }

    val comments: Loader<List<CommitComment>> = freshLoader { store.load(sha) }

    val checks: Loader<List<CheckEntry>> = freshLoader { github.loadChecks(repo, sha) }

    fun refresh() {
        commit.refresh()
        files.refresh()
        comments.refresh()
    }

    fun addComment(target: CommentTarget, text: String, onDone: () -> Unit) = action(COMMENT) {
        store.add(sha, target, text)
        comments.reload()
        onDone()
    }

    fun editComment(comment: CommitComment, text: String, onDone: () -> Unit) = action(COMMENT) {
        store.edit(comment, text)
        comments.reload()
        onDone()
    }

    fun deleteComment(comment: CommitComment) {
        val index = comments.state.value.valueOrNull.orEmpty().indexOfFirst { it.id == comment.id }
        if (index < 0) return
        comments.update { all -> all.filter { it.id != comment.id } }
        val restore = { all: List<CommitComment> -> all.toMutableList().apply { add(index.coerceAtMost(size), comment) } }
        action("delete:${comment.id}", onError = { comments.update(restore) }) { store.delete(comment) }
    }

    fun toggleReaction(comment: CommitComment, reaction: Reaction) {
        fun show(changed: CommitComment) = comments.update { all -> all.map { if (it.id == comment.id) changed else it } }
        show(comment.copy(reactions = comment.reactions.toggled(reaction)))
        action("react:${comment.id}", onError = { show(comment) }) { store.toggle(comment, reaction) }
    }

    companion object {
        const val COMMENT = "comment"
    }
}
