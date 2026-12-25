package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable

@Serializable
internal data class InvitationAccount(val login: String, val avatarUrl: String)

@Serializable
internal data class RepositoryInvitation(
    val id: Long,
    val repository: Repository,
    val inviter: InvitationAccount? = null,
    val permissions: String = "read",
    val createdAt: Instant? = null,
    val expired: Boolean = false,
) {
    @Serializable
    data class Repository(val fullName: String, val owner: InvitationAccount, val private: Boolean = false, val description: String? = null)
}

@Serializable
internal data class OrganizationInvitation(val role: String, val organization: Organization) {
    @Serializable
    data class Organization(val login: String, val avatarUrl: String, val description: String? = null)
}

internal data class Invitations(val repositories: List<RepositoryInvitation>, val organizations: List<OrganizationInvitation>)

internal class InvitationsModel(private val github: GitHubClient) : ScreenModel() {
    val webUrl: String = github.host.webUrl

    val invitations: Loader<Invitations> = freshLoader {
        coroutineScope {
            val repositories = async { github.get<List<RepositoryInvitation>>("/user/repository_invitations", "per_page" to 100) }
            val organizations = async {
                try {
                    github.get<List<OrganizationInvitation>>(MEMBERSHIPS, "state" to "pending", "per_page" to 100)
                } catch (_: GitHubException.Forbidden) {
                    // Tokens without access to organizations still work for repositories.
                    emptyList()
                }
            }
            Invitations(repositories.await(), organizations.await())
        }
    }

    fun accept(invitation: RepositoryInvitation) = answer("repository:${invitation.id}", "You can now work on ${invitation.repository.fullName}", { it.without(invitation) }) {
        github.patch<Unit>("/user/repository_invitations/${invitation.id}")
    }

    fun decline(invitation: RepositoryInvitation) = answer("repository:${invitation.id}", "Invitation declined", { it.without(invitation) }) {
        github.delete("/user/repository_invitations/${invitation.id}")
    }

    fun join(invitation: OrganizationInvitation) = answer(
        "organization:${invitation.organization.login}",
        "You are now a member of ${invitation.organization.login}",
        { it.copy(organizations = it.organizations - invitation) },
    ) {
        github.patch<Unit>("$MEMBERSHIPS/${invitation.organization.login}", jsonBody("state" to "active"))
    }

    private fun Invitations.without(invitation: RepositoryInvitation) = copy(repositories = repositories - invitation)

    private fun answer(key: String, success: String, change: (Invitations) -> Invitations, request: suspend () -> Unit) {
        val before = invitations.state.value.valueOrNull ?: return
        invitations.update(change)
        action(key, onError = { invitations.update { before } }) {
            request()
            showMessage(success)
        }
    }

    private companion object {
        const val MEMBERSHIPS = "/user/memberships/orgs"
    }
}
