package io.github.kuucheen.bettergithub.feature.pulls.detail

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.conversation.CommentController
import io.github.kuucheen.bettergithub.core.conversation.ComposerState
import io.github.kuucheen.bettergithub.core.conversation.MetadataController
import io.github.kuucheen.bettergithub.core.conversation.PULL_TIMELINE_TYPES
import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import io.github.kuucheen.bettergithub.core.conversation.cachedQueryWithProjects
import io.github.kuucheen.bettergithub.core.conversation.changeComment
import io.github.kuucheen.bettergithub.core.conversation.commentController
import io.github.kuucheen.bettergithub.core.conversation.composerState
import io.github.kuucheen.bettergithub.core.conversation.metadataController
import io.github.kuucheen.bettergithub.core.conversation.queryWithProjects
import io.github.kuucheen.bettergithub.core.conversation.toEntry
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdatePullRequestInput
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullDetailQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullTimelineQuery
import io.github.kuucheen.bettergithub.feature.pulls.graphql.UpdatePullMutation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** A pull request with its timeline. Reviews, checks and merging have their own models. */
class PullModel(
    private val repo: RepoId,
    private val number: Int,
    private val github: GitHubClient,
    drafts: DraftStore,
) : ScreenModel() {
    val pull: Loader<PullDetail> = loader {
        github.cachedQueryWithProjects { withProjects -> PullDetailQuery(repo.owner, repo.name, number, withProjects) }
            .map { Cached(it.value.toDetail(repo, number), it.isFresh) }
    }

    /** Where the last loaded page of the timeline starts, for looking for newer entries. */
    private var lastPageCursor: String? = null

    val timeline: Pager<TimelineEntry> = pager(TimelineEntry::id) { cursor -> loadPage(cursor).also { lastPageCursor = cursor } }

    val comments: CommentController = commentController(github) { id, change ->
        pull.update { it.copy(body = if (it.body.id == id) change(it.body) ?: it.body else it.body) }
        timeline.update { it.changeComment(id, change) }
    }

    val metadata: MetadataController = metadataController(github, onSaved = ::loadNewEntries) { change ->
        pull.update { it.copy(metadata = change(it.metadata)) }
    }

    /** The commit the commits, files and checks were loaded for. See [PullModels.follow]. */
    internal var followedHead: String? = null

    /** The entry a link led to, once the list has scrolled there. */
    internal var scrolledTo: String? = null

    val composer: ComposerState = composerState(drafts, "$repo#$number")

    private suspend fun loadPage(cursor: String?): Page<TimelineEntry> {
        val items = github.queryWithProjects { withProjects ->
            PullTimelineQuery(repo.owner, repo.name, number, PULL_TIMELINE_TYPES, cursor, withProjects)
        }.repository?.pullRequest?.timelineItems ?: throw GitHubException.NotFound()
        return Page(
            items.nodes.orEmpty().mapNotNull { it?.pullTimelineItem?.toEntry(number) },
            items.pageInfo.endCursor.takeIf { items.pageInfo.hasNextPage },
        )
    }

    /** Whether something happened that isn't in the timeline yet. */
    private var hasNews = false

    /** Loads the end of the timeline again, without losing the pages before it. */
    fun loadNewEntries() {
        if (!timeline.state.value.endReached) return
        hasNews = true
        action("timeline") {
            while (hasNews) {
                hasNews = false
                loadEnd()
            }
        }
    }

    private suspend fun loadEnd() {
        var cursor = lastPageCursor
        do {
            val page = loadPage(cursor)
            // After a refresh the timeline starts over, and these entries would leave a gap.
            if (!timeline.state.value.endReached) return
            val ids = page.items.mapTo(mutableSetOf()) { it.id }
            timeline.update { old -> old.filter { it.id !in ids } + page.items }
            lastPageCursor = cursor
            cursor = page.nextCursor
        } while (cursor != null)
    }

    /** Loads pages until one of the entries is what [isWanted] looks for, or there are no more. */
    suspend fun loadUntil(isWanted: (TimelineEntry) -> Boolean) {
        while (true) {
            val state = timeline.state.first { !it.loading }
            if (state.endReached || state.error != null || state.items.any(isWanted)) return
            timeline.loadMore()
        }
    }

    /** Throws `GitHubException`, so that the text isn't lost. */
    suspend fun comment(text: String) {
        comments.actions.add(pullId(), text)
        if (!timeline.state.value.endReached) showMessage("Your comment is at the end of the conversation")
        loadNewEntries()
    }

    /** Throws `GitHubException`, so that the dialog can stay open. */
    suspend fun setTitle(title: String) {
        github.mutate(UpdatePullMutation(UpdatePullRequestInput(pullRequestId = pullId(), title = Optional.present(title))))
        pull.update { it.copy(title = title) }
        loadNewEntries()
    }

    fun setBase(branch: String) = action("base") {
        github.mutate(UpdatePullMutation(UpdatePullRequestInput(pullRequestId = pullId(), baseRefName = Optional.present(branch))))
        refresh()
    }

    fun setMaintainersCanPush(allowed: Boolean) {
        pull.update { it.copy(maintainersCanPush = allowed) }
        action("maintainers", onError = { pull.update { it.copy(maintainersCanPush = !allowed) } }) {
            val input = UpdatePullRequestInput(pullRequestId = pullId(), maintainerCanModify = Optional.present(allowed))
            github.mutate(UpdatePullMutation(input))
            showMessage(if (allowed) "Maintainers can edit this pull request now" else "Maintainers can't edit this pull request any more")
        }
    }

    /** After changes that show up everywhere, such as merging. */
    fun refreshAfterChange() {
        pull.refresh()
        loadNewEntries()
    }

    fun refresh() {
        pull.refresh()
        timeline.refresh()
    }

    private fun pullId(): String = pull.state.value.valueOrNull?.id ?: throw GitHubException
        .Unexpected("The pull request hasn't been loaded yet.")
}
