package io.github.kuucheen.bettergithub.feature.profile.teams

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryPermission
import io.github.kuucheen.bettergithub.core.network.graphql.type.TeamMemberRole
import io.github.kuucheen.bettergithub.core.network.graphql.type.TeamNotificationSetting
import io.github.kuucheen.bettergithub.core.network.graphql.type.TeamReviewAssignmentAlgorithm
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.RepoItem
import io.github.kuucheen.bettergithub.feature.profile.graphql.TeamDetailsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.TeamMembersQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.TeamRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.profile.toItem
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

@Immutable
data class TeamDetails(
    val team: TeamItem,
    val viewerLogin: String,
    val canAdminister: Boolean,
    val notifies: Boolean,
    val repoCount: Int,
    val parent: TeamDetailsQuery.ParentTeam?,
    /** How reviews are shared out, or null if everyone in the team is asked. */
    val reviewAssignment: String?,
) {
    val input: TeamInput get() = TeamInput(team.name, team.description, team.isSecret, notifies)
}

@Immutable
data class TeamMember(val person: PersonItem, val isMaintainer: Boolean)

@Immutable
data class TeamRepo(val repo: RepoItem, val permission: RepositoryPermission) {
    /** Organizations can have roles of their own, which GitHub reports as the closest standard one. */
    val role: RepoRole? get() = RepoRole.entries.firstOrNull { it.permission == permission }
}

@Serializable
private data class TeamResponse(val slug: String)

/** Somebody who isn't in the organization yet gets an invitation, and is `pending` until they accept it. */
@Serializable
private data class TeamMembershipResponse(val state: String = "")

class TeamModel(private val org: String, private val slug: String, private val github: GitHubClient) : ScreenModel() {
    private val path = "/orgs/$org/teams/$slug"

    val details: Loader<TeamDetails> = loader {
        github.cachedQuery(TeamDetailsQuery(org, slug)).map { Cached(it.value.toDetails(), it.isFresh) }
    }

    val members: Pager<TeamMember> = pager({ it.person.id }) { cursor ->
        val page = github.query(TeamMembersQuery(org, slug, cursor)).organization?.team?.members ?: throw GitHubException.NotFound()
        val members = page.edges.orEmpty().mapNotNull { edge ->
            edge?.node?.personFields?.let { TeamMember(it.toItem(), edge.role == TeamMemberRole.MAINTAINER) }
        }
        Page(members, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    val children: Pager<TeamItem> = pager(TeamItem::id) { Page(github.childTeams(org, slug), null) }

    val repositories: Pager<TeamRepo> = pager({ it.repo.id }) { cursor ->
        val page = github.query(TeamRepositoriesQuery(org, slug, cursor)).organization?.team?.repositories ?: throw GitHubException.NotFound()
        val repos = page.edges.orEmpty().mapNotNull { edge -> edge?.node?.repoFields?.let { TeamRepo(it.toItem(), edge.permission) } }
        Page(repos, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    fun addMember(login: String, onDone: () -> Unit) = action(ADD) {
        val name = login.trim().removePrefix("@")
        val membership = github.put<TeamMembershipResponse>("$path/memberships/${name.encodeSegment()}", jsonBody("role" to "member"))
        onDone()
        members.refresh()
        details.refresh()
        showMessage(if (membership.state == "pending") "Invited $name" else "Added $name")
    }

    fun setMaintainer(member: TeamMember, isMaintainer: Boolean) {
        val show = { value: Boolean -> members.update { all -> all.map { if (it.person.id == member.person.id) it.copy(isMaintainer = value) else it } } }
        show(isMaintainer)
        action(member.person.id, onError = { show(!isMaintainer) }) {
            github.put<Unit>("$path/memberships/${member.person.login}", jsonBody("role" to if (isMaintainer) "maintainer" else "member"))
        }
    }

    fun removeMember(login: String) = action("remove:$login") {
        github.delete("$path/memberships/$login")
        members.update { all -> all.filter { it.person.login != login } }
        details.refresh()
    }

    fun addRepository(name: String, role: RepoRole, onDone: () -> Unit) = action(ADD) {
        val repo = RepoId.parse(name) ?: RepoId(org, name.trim())
        github.put<Unit>("$path/repos/$repo", jsonBody("permission" to role.value))
        onDone()
        repositories.refresh()
        details.refresh()
        showMessage("Added $repo")
    }

    fun setRole(entry: TeamRepo, role: RepoRole) {
        val show = { value: RepositoryPermission -> repositories.update { all -> all.map { if (it.repo.id == entry.repo.id) it.copy(permission = value) else it } } }
        show(role.permission)
        action(entry.repo.id, onError = { show(entry.permission) }) {
            github.put<Unit>("$path/repos/${entry.repo.summary.repo}", jsonBody("permission" to role.value))
        }
    }

    fun removeRepository(entry: TeamRepo) = action(entry.repo.id) {
        github.delete("$path/repos/${entry.repo.summary.repo}")
        repositories.update { all -> all.filter { it.repo.id != entry.repo.id } }
        details.refresh()
    }

    fun createChild(input: TeamInput, onDone: () -> Unit) = action(SAVE_TEAM) {
        github.post<Unit>("/orgs/$org/teams", input.body(details.state.value.valueOrNull?.team?.databaseId))
        onDone()
        children.refresh()
        details.refresh()
    }

    /** Changes the team. A new name also changes its address, which [onDone] gets. */
    fun change(input: TeamInput, onDone: (slug: String) -> Unit) = action(SAVE_TEAM) {
        val response = github.patch<TeamResponse>(path, input.body())
        onDone(response.slug)
        if (response.slug == slug) details.reload()
    }

    fun delete(onDeleted: () -> Unit) = action("delete") {
        github.delete(path)
        onDeleted()
    }

    companion object {
        /** The key of adding a member or a repository. */
        const val ADD = "add"
    }
}

private fun TeamDetailsQuery.Data.toDetails(): TeamDetails {
    val organization = organization ?: throw GitHubException.NotFound()
    val team = organization.team ?: throw GitHubException.NotFound()
    val assignment = if (team.reviewRequestDelegationEnabled) {
        val algorithm = when (team.reviewRequestDelegationAlgorithm) {
            TeamReviewAssignmentAlgorithm.LOAD_BALANCE -> "load balance"
            else -> "round robin"
        }
        "${plural(team.reviewRequestDelegationMemberCount ?: 1, "reviewer")}, $algorithm" +
            if (team.reviewRequestDelegationNotifyTeam) ", team is notified" else ""
    } else {
        null
    }
    return TeamDetails(
        team = team.teamFields.toItem(),
        viewerLogin = viewer.login,
        canAdminister = team.viewerCanAdminister || organization.viewerCanAdminister,
        notifies = team.notificationSetting == TeamNotificationSetting.NOTIFICATIONS_ENABLED,
        repoCount = team.repositories.totalCount,
        parent = team.parentTeam,
        reviewAssignment = assignment,
    )
}
