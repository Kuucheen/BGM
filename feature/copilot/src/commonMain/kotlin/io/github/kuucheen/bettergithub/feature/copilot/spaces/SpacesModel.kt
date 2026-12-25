package io.github.kuucheen.bettergithub.feature.copilot.spaces

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.graphql.MyOrganizationsQuery
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import kotlinx.coroutines.flow.map

/** The address of the Spaces of a user or organization in the API. */
internal fun spacesPath(login: String, isOrg: Boolean): String = "/${if (isOrg) "orgs" else "users"}/$login/copilot-spaces"

internal class SpacesModel(
    private val owner: Route.CopilotSpaces,
    private val github: GitHubClient,
    private val accounts: AccountManager,
) : ScreenModel() {
    private val path = spacesPath(owner.login, owner.isOrg)

    /** Login of the user, whose own Spaces are the first choice in the list of owners. */
    val viewer: String? get() = accounts.state.value.active?.login

    val organizations: Loader<List<String>> = loader {
        github.cachedQuery(MyOrganizationsQuery()).map { result ->
            Cached(result.value.viewer.organizations.nodes.orEmpty().mapNotNull { it?.login }, result.isFresh)
        }
    }

    val spaces: Pager<Space> = pager(Space::number) { cursor ->
        github.needing(Requirement.readSpaces(owner.isOrg)) { getPage(path, cursor, itemsKey = "spaces") }
    }

    fun create(draft: SpaceDraft, onCreated: (Route.CopilotSpace) -> Unit) = action(CREATE) {
        val space = github.needing(Requirement.changeSpaces(owner.isOrg)) { post<Space>(path, draft.body()) }
        spaces.update { listOf(space) + it }
        onCreated(Route.CopilotSpace(owner.login, space.number, owner.isOrg))
    }

    companion object {
        const val CREATE = "create"
    }
}
