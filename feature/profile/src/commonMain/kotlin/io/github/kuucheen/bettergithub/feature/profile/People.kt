package io.github.kuucheen.bettergithub.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.profile.graphql.FollowOrganizationMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.FollowUserMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.PeopleByIdQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.SearchPeopleQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.UnfollowOrganizationMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.UnfollowUserMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.OrganizationFields
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.PersonFields
import kotlinx.serialization.Serializable

/** A person or organization in a list, with what is needed to follow them. [databaseId] is the id the REST API uses. */
@Immutable
data class PersonItem(
    val id: String,
    val summary: UserSummary,
    val databaseId: Int? = null,
    val isFollowing: Boolean = false,
    val canFollow: Boolean = false,
    val isViewer: Boolean = false,
    val isAdministered: Boolean = false,
) {
    val login: String get() = summary.login

    /** Whether the name or login contains [query]. */
    fun matches(query: String): Boolean =
        query.isBlank() || login.contains(query.trim(), ignoreCase = true) || summary.name.orEmpty().contains(query.trim(), ignoreCase = true)
}

internal fun PersonFields.toItem() = PersonItem(
    id = id,
    summary = UserSummary(login, name, avatarUrl, bio),
    databaseId = databaseId,
    isFollowing = viewerIsFollowing,
    canFollow = viewerCanFollow,
    isViewer = isViewer,
)

internal fun OrganizationFields.toItem() = PersonItem(
    id = id,
    summary = UserSummary(login, name, avatarUrl, description, isOrganization = true),
    isFollowing = viewerIsFollowing,
    canFollow = true,
    isAdministered = viewerCanAdminister,
)

/** The fields shared by all REST responses about people. */
@Serializable
internal data class PersonResponse(val login: String, val nodeId: String, val avatarUrl: String)

internal suspend fun GitHubClient.setFollowing(person: PersonItem, follow: Boolean) =
    setFollowing(person.id, person.summary.isOrganization, follow)

internal suspend fun GitHubClient.setFollowing(id: String, isOrganization: Boolean, follow: Boolean) {
    when {
        isOrganization -> mutate(if (follow) FollowOrganizationMutation(id) else UnfollowOrganizationMutation(id))
        else -> mutate(if (follow) FollowUserMutation(id) else UnfollowUserMutation(id))
    }
}

/** Looks up names, bios and follow states for people from a REST response, keeping their order. */
internal suspend fun GitHubClient.peopleOf(responses: List<PersonResponse>): List<PersonItem> {
    if (responses.isEmpty()) return emptyList()
    val people = query(PeopleByIdQuery(responses.map { it.nodeId })).nodes.mapNotNull { it?.personFields?.toItem() }.associateBy { it.login }
    return responses.map { people[it.login] ?: PersonItem(it.nodeId, UserSummary(it.login, null, it.avatarUrl)) }
}

internal suspend fun GitHubClient.searchPeople(query: String): List<PersonItem> =
    if (query.isBlank()) emptyList() else query(SearchPeopleQuery("$query type:user")).search.nodes.orEmpty().mapNotNull { it?.personFields?.toItem() }

@Composable
internal fun PersonRow(person: PersonItem, onFollow: (PersonItem) -> Unit) {
    UserRow(
        person.summary,
        trailing = if (person.canFollow) {
            { Button(if (person.isFollowing) "Unfollow" else "Follow", { onFollow(person) }, size = ButtonSize.Small) }
        } else {
            null
        },
    )
}
