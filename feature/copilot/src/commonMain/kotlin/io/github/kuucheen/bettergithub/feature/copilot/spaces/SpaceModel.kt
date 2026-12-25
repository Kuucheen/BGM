package io.github.kuucheen.bettergithub.feature.copilot.spaces

import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.copilot.graphql.RepositoryIdQuery
import io.github.kuucheen.bettergithub.feature.copilot.shared.Directory
import io.github.kuucheen.bettergithub.feature.copilot.shared.Requirement
import io.github.kuucheen.bettergithub.feature.copilot.shared.needing
import io.github.kuucheen.bettergithub.feature.copilot.shared.quietly
import io.github.kuucheen.bettergithub.feature.copilot.shared.toChoice
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

/** [collaborators] is null for people who may not see them, which is everybody but admins. */
internal data class SpaceDetails(val space: Space, val resources: List<Resource>, val collaborators: List<Collaborator>?)

@Serializable
private data class ResourceList(val resources: List<ResourceResponse>)

@Serializable
private data class CollaboratorList(val collaborators: List<Collaborator>)

internal class SpaceModel(private val route: Route.CopilotSpace, private val github: GitHubClient) : ScreenModel() {
    private val path = "${spacesPath(route.login, route.isOrg)}/${route.number}"
    private val directory = Directory(github)

    val details: Loader<SpaceDetails> = freshLoader {
        github.needing(Requirement.readSpaces(route.isOrg)) {
            coroutineScope {
                val space = async { get<Space>(path) }
                val resources = async { directory.describe(get<ResourceList>("$path/resources").resources) }
                val collaborators = async { quietly { get<CollaboratorList>("$path/collaborators").collaborators } }
                SpaceDetails(space.await(), resources.await(), collaborators.await())
            }
        }
    }

    fun save(draft: SpaceDraft, onSaved: () -> Unit) = change(SAVE) {
        val space = put<Space>(path, draft.body())
        details.update { it.copy(space = space) }
        onSaved()
    }

    fun delete(onDeleted: () -> Unit) = change(DELETE) {
        delete(path)
        onDeleted()
    }

    fun addNote(name: String, text: String, onAdded: () -> Unit) = change(ADD) {
        add(post("$path/resources", noteBody(name, text)))
        onAdded()
    }

    fun addLink(link: LinkedResource, onAdded: () -> Unit) = change(ADD) {
        val repository = query(RepositoryIdQuery(link.repo.owner, link.repo.name)).repository?.repositoryChoiceFields?.toChoice()
            ?: throw GitHubException.NotFound("There is no repository ${link.repo}, or you can't see it.")
        add(post("$path/resources", link.body(repository.databaseId)))
        onAdded()
    }

    fun remove(resource: Resource) {
        val before = details.state.value.valueOrNull?.resources ?: return
        details.update { it.copy(resources = it.resources - resource) }
        change("resource:${resource.id}", onError = { details.update { it.copy(resources = before) } }) { delete("$path/resources/${resource.id}") }
    }

    fun invite(login: String, role: SpaceRole, onInvited: () -> Unit) = change(INVITE) {
        post<Unit>("$path/collaborators", jsonBody("actor_type" to "User", "actor_identifier" to login.trim().removePrefix("@"), "role" to role.value))
        reloadCollaborators()
        onInvited()
    }

    /** [SpaceRole.None] removes the collaborator. */
    fun setRole(collaborator: Collaborator, role: SpaceRole) {
        val before = details.state.value.valueOrNull?.collaborators ?: return
        showCollaborators(before.mapNotNull { if (it != collaborator) it else it.copy(role = role).takeIf { role != SpaceRole.None } })
        val address = "$path/collaborators/${if (collaborator.isTeam) "Team" else "User"}/${collaborator.identifier.encodeSegment()}"
        change("collaborator:${collaborator.id}", onError = { showCollaborators(before) }) {
            if (role == SpaceRole.None) delete(address) else put<Unit>(address, jsonBody("role" to role.value))
        }
    }

    private suspend fun add(response: ResourceResponse) {
        val resource = directory.describe(listOf(response)).single()
        // Adding a file twice answers with the existing entry.
        details.update { it.copy(resources = (it.resources + resource).distinctBy(Resource::id)) }
    }

    private suspend fun reloadCollaborators() {
        val current = quietly { github.get<CollaboratorList>("$path/collaborators").collaborators } ?: return
        showCollaborators(current)
    }

    private fun showCollaborators(collaborators: List<Collaborator>) = details.update { it.copy(collaborators = collaborators) }

    private fun change(key: String, onError: (GitHubException) -> Unit = {}, block: suspend GitHubClient.() -> Unit) =
        action(key, onError) { github.needing(Requirement.changeSpaces(route.isOrg), block) }

    companion object {
        const val SAVE = "save"
        const val DELETE = "delete"
        const val ADD = "add"
        const val INVITE = "invite"
    }
}
