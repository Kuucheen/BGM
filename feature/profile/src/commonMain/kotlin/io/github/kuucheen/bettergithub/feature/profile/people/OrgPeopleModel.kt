package io.github.kuucheen.bettergithub.feature.profile.people

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.encodeSegment
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrganizationMemberRole
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.LoadProgress
import io.github.kuucheen.bettergithub.feature.profile.LocalList
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.PersonResponse
import io.github.kuucheen.bettergithub.feature.profile.graphql.MembersQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.OrganizationAccessQuery
import io.github.kuucheen.bettergithub.feature.profile.peopleOf
import io.github.kuucheen.bettergithub.feature.profile.repos.TYPING_DELAY
import io.github.kuucheen.bettergithub.feature.profile.setFollowing
import io.github.kuucheen.bettergithub.feature.profile.toItem
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** What the user may do in an organization. */
data class OrgAccess(val viewerLogin: String, val isMember: Boolean, val isOwner: Boolean, val canCreateTeams: Boolean)

internal fun OrganizationAccessQuery.Data.toAccess(): OrgAccess {
    val organization = organization ?: throw GitHubException.NotFound()
    return OrgAccess(viewer.login, organization.viewerIsAMember, organization.viewerCanAdminister, organization.viewerCanCreateTeams)
}

/** A member of an organization. Only members see roles, and only owners see who uses two-factor authentication. */
@Immutable
data class Member(val person: PersonItem, val isOwner: Boolean? = null, val hasTwoFactor: Boolean? = null)

enum class MemberRoleFilter(val title: String) { All("All roles"), Owners("Owners"), Members("Members") }

@Immutable
data class MemberFilter(val query: String = "", val role: MemberRoleFilter = MemberRoleFilter.All, val withoutTwoFactor: Boolean = false) {
    val isActive: Boolean get() = this != MemberFilter()

    fun matches(member: Member): Boolean = member.person.matches(query) &&
        (role == MemberRoleFilter.All || member.isOwner == (role == MemberRoleFilter.Owners)) &&
        (!withoutTwoFactor || member.hasTwoFactor == false)
}

@Serializable
data class OrgInvitation(
    val id: Long,
    val login: String? = null,
    val email: String? = null,
    val role: String = "",
    val createdAt: Instant? = null,
    val inviter: Inviter? = null,
) {
    @Serializable
    data class Inviter(val login: String)

    val invitee: String get() = login ?: email.orEmpty()
}

@Serializable
private data class AccountId(val id: Long)

class OrgPeopleModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    val access: Loader<OrgAccess> = loader { github.cachedQuery(OrganizationAccessQuery(org)).map { Cached(it.value.toAccess(), it.isFresh) } }

    private val _filter = MutableStateFlow(MemberFilter())
    val filter: StateFlow<MemberFilter> = _filter.asStateFlow()

    private val allMembers = LocalList(::loadMembers)

    val members: Pager<Member> = pager({ it.person.id }) { cursor -> allMembers.page(cursor, matches = filter.value::matches) }

    /** The number of members, whatever the filter. */
    val progress: StateFlow<LoadProgress> = allMembers.progress

    val collaborators: Pager<PersonItem> = pager(PersonItem::id) { cursor ->
        val page = github.getPage<PersonResponse>("/orgs/$org/outside_collaborators", cursor)
        Page(github.peopleOf(page.items), page.nextCursor)
    }

    val invitations: Pager<OrgInvitation> = pager(OrgInvitation::id) { cursor -> github.getPage<OrgInvitation>("/orgs/$org/invitations", cursor) }

    init {
        viewModelScope.launch {
            filter.drop(1).debounce(TYPING_DELAY).collect {
                allMembers.keepLoaded()
                members.refresh(clear = true)
            }
        }
    }

    fun changeFilter(change: (MemberFilter) -> MemberFilter) = _filter.update(change)

    fun toggleFollow(person: PersonItem) {
        val show = { following: Boolean -> showMember(person) { it.copy(person = it.person.copy(isFollowing = following)) } }
        show(!person.isFollowing)
        action(person.id, onError = { show(person.isFollowing) }) { github.setFollowing(person, !person.isFollowing) }
    }

    fun setOwner(person: PersonItem, isOwner: Boolean) {
        showMember(person) { it.copy(isOwner = isOwner) }
        action(person.id, onError = { showMember(person) { it.copy(isOwner = !isOwner) } }) {
            github.put<Unit>("/orgs/$org/memberships/${person.login}", jsonBody("role" to if (isOwner) "admin" else "member"))
        }
    }

    fun removeMember(person: PersonItem) = action(person.id) {
        github.delete("/orgs/$org/memberships/${person.login}")
        hideMember(person)
        showMessage("Removed ${person.login}")
    }

    fun convertToCollaborator(person: PersonItem) = action(person.id) {
        github.put<Unit>("/orgs/$org/outside_collaborators/${person.login}")
        hideMember(person)
        collaborators.refresh()
        showMessage("${person.login} is an outside collaborator now")
    }

    fun removeCollaborator(person: PersonItem) = action(person.id) {
        github.delete("/orgs/$org/outside_collaborators/${person.login}")
        collaborators.update { all -> all.filter { it.id != person.id } }
        showMessage("Removed ${person.login}")
    }

    /** Invites a GitHub user or, if [invitee] is an email address, whoever it belongs to. */
    fun invite(invitee: String, asOwner: Boolean, onDone: () -> Unit) = action(INVITE) {
        val role = if (asOwner) "admin" else "direct_member"
        val body = if ('@' in invitee.drop(1)) {
            jsonBody("email" to invitee, "role" to role)
        } else {
            jsonBody("invitee_id" to github.get<AccountId>("/users/${invitee.removePrefix("@").encodeSegment()}").id, "role" to role)
        }
        github.post<Unit>("/orgs/$org/invitations", body)
        onDone()
        invitations.refresh()
        showMessage("Invited $invitee")
    }

    fun cancelInvitation(invitation: OrgInvitation) = action("invitation:${invitation.id}") {
        github.delete("/orgs/$org/invitations/${invitation.id}")
        invitations.update { it - invitation }
    }

    private fun hideMember(person: PersonItem) {
        allMembers.remove { it.person.id == person.id }
        members.update { all -> all.filter { it.person.id != person.id } }
    }

    private fun showMember(person: PersonItem, change: (Member) -> Member) {
        val changeOne = { member: Member -> if (member.person.id == person.id) change(member) else member }
        allMembers.update(changeOne)
        members.update { it.map(changeOne) }
    }

    private suspend fun loadMembers(cursor: String?): Page<Member> {
        val page = github.query(MembersQuery(org, LocalList.sizeOfPage(cursor), cursor)).organization?.membersWithRole ?: throw GitHubException.NotFound()
        val members = page.edges.orEmpty().mapNotNull { edge ->
            edge?.node?.personFields?.toItem()?.let { Member(it, edge.role?.let { role -> role == OrganizationMemberRole.ADMIN }, edge.hasTwoFactorEnabled) }
        }
        return Page(members, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    companion object {
        const val INVITE = "invite"
    }
}
