package io.github.kuucheen.bettergithub.feature.reposettings.access

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.allPages
import io.github.kuucheen.bettergithub.feature.reposettings.inPath
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** What somebody may do. [api] is the name when setting it, [apiName] when reading it. */
enum class Role(val api: String, val apiName: String, val description: String) {
    Read("pull", "read", "Recommended for non-code contributors who want to view or discuss your project."),
    Triage(
        "triage", "triage",
        "Recommended for contributors who need to manage issues, discussions, and pull requests without write access.",
    ),
    Write("push", "write", "Recommended for contributors who actively push to your project."),
    Maintain(
        "maintain", "maintain",
        "Recommended for project managers who need to manage the repository without access to sensitive or destructive actions.",
    ),
    Admin(
        "admin", "admin",
        "Recommended for people who need full access to the project, including sensitive and destructive actions " +
            "like managing security or deleting a repository.",
    ),
    ;

    companion object {
        /** Null for the custom roles of an organization. */
        fun of(name: String): Role? = entries.firstOrNull { it.api == name || it.apiName == name }

        fun title(name: String): String = of(name)?.name ?: name.replaceFirstChar(Char::uppercase)
    }
}

@Serializable
data class RepositoryOwner(val login: String, val type: String)

@Serializable
data class RepositoryAccess(val visibility: String, val owner: RepositoryOwner) {
    val isInOrganization: Boolean get() = owner.type == "Organization"
}

@Serializable
data class Collaborator(val login: String, val avatarUrl: String, val roleName: String)

@Serializable
data class Person(val login: String, val avatarUrl: String)

/** Invitations by email have no [invitee]. */
@Serializable
data class Invitation(
    val id: Long,
    val invitee: Person? = null,
    val inviter: Person? = null,
    val permissions: String,
    val createdAt: Instant,
    val expired: Boolean = false,
)

@Serializable
data class TeamAccess(val id: Long, val name: String, val slug: String, val permission: String, val description: String? = null)

enum class Affiliation(val api: String, val title: String) {
    Direct("direct", "Direct access"),
    Outside("outside", "Outside collaborators"),
    All("all", "Everyone with access"),
}

class AccessModel(private val repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo"

    var affiliation = Affiliation.Direct
        private set

    val repository: Loader<RepositoryAccess> = loader { github.cachedGet(path) }

    val invitations: Loader<List<Invitation>> = freshLoader {
        optional { allPages { github.getPage<Invitation>("$path/invitations", it, perPage = 100) } }.orEmpty()
    }

    val teams: Loader<List<TeamAccess>> = freshLoader {
        optional { allPages { github.getPage<TeamAccess>("$path/teams", it, perPage = 100) } }.orEmpty()
    }

    val collaborators: Pager<Collaborator> = pager(Collaborator::login) { cursor ->
        github.getPage("$path/collaborators", cursor, "affiliation" to affiliation.api, perPage = 50)
    }

    fun show(affiliation: Affiliation) {
        this.affiliation = affiliation
        collaborators.refresh(clear = true)
    }

    fun refresh() {
        invitations.refresh()
        teams.refresh()
        collaborators.refresh()
    }

    /** Repositories of people know no roles; everybody invited there may write. */
    fun add(actor: Actor, role: Role?) = action("add") {
        if (actor.kind == ActorKind.Team) {
            github.put<Unit>(teamPath(actor.handle), jsonBody("permission" to role?.api))
            teams.reload()
            showMessage("${actor.name} has access now.")
        } else {
            github.put<Unit>("$path/collaborators/${actor.handle.inPath}", jsonBody("permission" to role?.api))
            invitations.reload()
            collaborators.refresh()
            val invited = invitations.state.value.valueOrNull.orEmpty().any { it.invitee?.login == actor.handle }
            showMessage(if (invited) "Invitation sent to ${actor.handle}." else "${actor.handle} has access now.")
        }
    }

    fun setRole(collaborator: Collaborator, role: Role) {
        fun show(name: String) = collaborators.update { list -> list.map { if (it.login == collaborator.login) it.copy(roleName = name) else it } }
        show(role.apiName)
        action("role:${collaborator.login}", onError = { show(collaborator.roleName) }) {
            github.put<Unit>("$path/collaborators/${collaborator.login.inPath}", jsonBody("permission" to role.api))
        }
    }

    fun remove(collaborator: Collaborator) {
        val before = collaborators.state.value.items
        collaborators.update { it - collaborator }
        action("remove:${collaborator.login}", onError = { collaborators.update { before + (it - before.toSet()) } }) {
            github.delete("$path/collaborators/${collaborator.login.inPath}")
        }
    }

    fun setRole(team: TeamAccess, role: Role) =
        teams.change("team:${team.id}", team.permission, role.api, { new -> map { if (it.id == team.id) it.copy(permission = new) else it } }) {
            github.put<Unit>(teamPath(team.slug), jsonBody("permission" to role.api))
        }

    fun remove(team: TeamAccess) {
        val before = teams.state.value.valueOrNull.orEmpty()
        teams.change("team:${team.id}", before, before - team, { it }) { github.delete(teamPath(team.slug)) }
    }

    fun setRole(invitation: Invitation, role: Role) = invitations.change(
        "invitation:${invitation.id}", invitation.permissions, role.apiName,
        { new -> map { if (it.id == invitation.id) it.copy(permissions = new) else it } },
    ) { github.patch<Unit>("$path/invitations/${invitation.id}", jsonBody("permissions" to role.apiName)) }

    fun cancel(invitation: Invitation) {
        val before = invitations.state.value.valueOrNull.orEmpty()
        invitations.change("invitation:${invitation.id}", before, before - invitation, { it }) {
            github.delete("$path/invitations/${invitation.id}")
        }
    }

    private fun teamPath(slug: String) = "/orgs/${repo.owner}/teams/${slug.inPath}/repos/$repo"
}
