package io.github.kuucheen.bettergithub.feature.notifications.settings

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.notifications.graphql.SetSubscriptionMutation
import io.github.kuucheen.bettergithub.feature.notifications.graphql.WatchedRepositoriesQuery

internal data class WatchedRepo(val id: String, val repo: RepoId, val avatarUrl: String, val isPrivate: Boolean, val state: SubscriptionState)

/** The repositories the user watches. One that is no longer watched stays listed until a reload, in case it was a mistake. */
internal class WatchingModel(private val github: GitHubClient) : ScreenModel() {
    val repos: Pager<WatchedRepo> = pager(WatchedRepo::id) { cursor ->
        val watching = github.query(WatchedRepositoriesQuery(cursor)).viewer.watching
        Page(
            items = watching.nodes.orEmpty().filterNotNull().map { node ->
                WatchedRepo(
                    id = node.id,
                    repo = RepoId(node.owner.login, node.name),
                    avatarUrl = node.owner.avatarUrl,
                    isPrivate = node.isPrivate,
                    state = node.viewerSubscription ?: SubscriptionState.SUBSCRIBED,
                )
            },
            nextCursor = watching.pageInfo.endCursor.takeIf { watching.pageInfo.hasNextPage },
            totalCount = watching.totalCount,
        )
    }

    fun setState(repo: WatchedRepo, state: SubscriptionState) {
        val key = "watch:${repo.id}"
        // A second change at the same time would be dropped, but still be shown.
        if (key in running.value) return
        show(repo.id, state)
        action(key, onError = { show(repo.id, repo.state) }) { github.mutate(SetSubscriptionMutation(repo.id, state)) }
    }

    private fun show(id: String, state: SubscriptionState) = repos.update { list -> list.map { if (it.id == id) it.copy(state = state) else it } }
}
