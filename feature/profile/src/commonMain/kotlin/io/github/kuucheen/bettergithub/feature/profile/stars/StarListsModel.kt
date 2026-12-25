package io.github.kuucheen.bettergithub.feature.profile.stars

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.graphql.CreateStarListMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.DeleteStarListMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.MoreStarListMembersQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.SetStarListsMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.StarListDetailsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.StarListMembersQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.StarListsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.UpdateStarListMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.StarListFields
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.StarListMemberPage
import kotlinx.coroutines.flow.map

/** One of the lists somebody sorted their stars into. */
@Immutable
data class StarList(val id: String, val name: String, val description: String, val isPrivate: Boolean, val count: Int)

data class StarLists(val isOwn: Boolean, val lists: List<StarList>)

internal fun StarListFields.toList() = StarList(id, name, description.orEmpty(), isPrivate, items.totalCount)

/** All lists of a person. */
class StarListsModel(private val login: String, private val github: GitHubClient) : ScreenModel() {
    val lists: Loader<StarLists> = loader {
        github.cachedQuery(StarListsQuery(login)).map { cached ->
            val user = cached.value.user ?: throw GitHubException.NotFound()
            Cached(StarLists(user.isViewer, user.lists.nodes.orEmpty().mapNotNull { it?.starListFields?.toList() }), cached.isFresh)
        }
    }

    fun create(name: String, description: String, isPrivate: Boolean) = action("create") {
        github.mutate(CreateStarListMutation(name, description.ifEmpty { null }, isPrivate))
        lists.reload()
    }
}

/** One list, for its heading, changing and deleting it. */
class StarListModel(private val id: String, private val github: GitHubClient) : ScreenModel() {
    /** The list and whether it belongs to the user. */
    val list: Loader<Pair<StarList, Boolean>> = loader {
        github.cachedQuery(StarListDetailsQuery(id)).map { cached ->
            val list = cached.value.node?.onUserList ?: throw GitHubException.NotFound()
            Cached(list.starListFields.toList() to list.user.isViewer, cached.isFresh)
        }
    }

    fun change(name: String, description: String, isPrivate: Boolean) {
        if (CHANGE in running.value) return
        val (before, isOwn) = list.state.value.valueOrNull ?: return
        list.update { before.copy(name = name, description = description, isPrivate = isPrivate) to isOwn }
        action(CHANGE, onError = { list.update { before to isOwn } }) {
            github.mutate(UpdateStarListMutation(id, name, description, isPrivate))
        }
    }

    fun delete(onDeleted: () -> Unit) = action("delete") {
        github.mutate(DeleteStarListMutation(id))
        onDeleted()
    }

    private companion object {
        const val CHANGE = "change"
    }
}

/** Which of the user's lists a repository is in. */
class RepoListsModel(private val repoId: String, private val github: GitHubClient) : ScreenModel() {
    val lists: Loader<Map<StarList, Boolean>> = freshLoader {
        github.query(StarListMembersQuery()).viewer.lists.nodes.orEmpty().filterNotNull()
            .associate { it.starListFields.toList() to contains(it.starListFields.id, it.members.starListMemberPage) }
    }

    fun toggle(list: StarList, onChanged: (list: StarList, contained: Boolean) -> Unit) {
        val contained = lists.state.value.valueOrNull?.get(list) != true
        // GitHub gets all lists at once, so a second change has to wait for the first.
        if (SAVE in running.value) return
        lists.update { it + (list to contained) }
        action(SAVE, onError = { lists.update { it + (list to !contained) } }) {
            save()
            onChanged(list, contained)
        }
    }

    fun create(name: String, description: String, isPrivate: Boolean) = action(SAVE) {
        val created = github.mutate(CreateStarListMutation(name, description.ifEmpty { null }, isPrivate)).createUserList?.list ?: return@action
        lists.update { it + (created.starListFields.toList() to true) }
        save()
    }

    private suspend fun save() {
        val ids = lists.state.value.valueOrNull.orEmpty().filterValues { it }.keys.map { it.id }
        github.mutate(SetStarListsMutation(repoId, ids))
    }

    private suspend fun contains(listId: String, firstPage: StarListMemberPage): Boolean {
        var page = firstPage
        while (true) {
            if (page.nodes.orEmpty().any { it?.onRepository?.id == repoId }) return true
            if (!page.pageInfo.hasNextPage) return false
            page = github.query(MoreStarListMembersQuery(listId, page.pageInfo.endCursor)).node?.onUserList?.items?.starListMemberPage ?: return false
        }
    }

    private companion object {
        const val SAVE = "save"
    }
}
