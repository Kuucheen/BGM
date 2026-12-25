package io.github.kuucheen.bettergithub.feature.profile.overview

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.graphql.ActivityQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.ChangeStatusMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.ContributionsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.ProfileQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.StatusOrganizationsQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.ViewerProfileQuery
import io.github.kuucheen.bettergithub.feature.profile.setFollowing
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

/** The profile of [login], or of the signed-in user when that is null. */
class ProfileModel(private val login: String?, private val github: GitHubClient) : ScreenModel() {
    val profile: Loader<Profile> = loader {
        if (login == null) {
            github.cachedQuery(ViewerProfileQuery()).map { Cached(Profile(it.value.viewer.personProfile.login, it.value.viewer.personProfile), it.isFresh) }
        } else {
            github.cachedQuery(ProfileQuery(login)).map { Cached(it.value.toProfile(), it.isFresh) }
        }
    }

    val publicProfile: Loader<PublicProfile> = loader {
        flow { emitAll(github.cachedGet<PublicProfile>("/users/${currentLogin()}")) }
    }

    val readme: Loader<Readme?> = freshLoader { loadReadme() }

    private val _year = MutableStateFlow<Int?>(null)

    /** The year of the contributions; null means the last twelve months. */
    val year: StateFlow<Int?> = _year.asStateFlow()

    val contributions: Loader<Contributions> = loader {
        val year = _year.value
        val from = year?.let { LocalDate(it, 1, 1).startOfDay() }
        val to = year?.let { lastSecondBefore(LocalDate(it + 1, 1, 1)) }
        flow {
            val results = github.cachedQuery(ContributionsQuery(currentLogin(), from, to))
            emitAll(
                results.map {
                    val collection = it.value.user?.contributionsCollection ?: throw GitHubException.NotFound()
                    Cached(collection.toContributions(year), it.isFresh)
                },
            )
        }
    }

    val activity: Pager<ActivityMonth> = pager(ActivityMonth::start, ::loadActivity)

    val isBlocked: Loader<Boolean> = freshLoader { github.check("/user/blocks/${currentLogin()}") }

    val membership: Loader<Membership> = freshLoader {
        val profile = currentProfile()
        val role = github.get<MembershipResponse>("/user/memberships/orgs/${profile.login}").role
        Membership(role == "admin", github.check("/orgs/${profile.login}/public_members/${profile.viewerLogin}"))
    }

    val statusOrganizations: Loader<List<StatusOrganizationsQuery.Node>> = freshLoader {
        github.query(StatusOrganizationsQuery()).viewer.organizations.nodes.orEmpty().filterNotNull()
    }

    fun refresh() {
        profile.refresh()
        readme.refresh()
        if (profile.state.value.valueOrNull?.isOrganization == false) {
            contributions.refresh()
            activity.refresh()
        }
    }

    fun showYear(year: Int?) {
        _year.value = year
        contributions.refresh()
        activity.refresh(clear = true)
    }

    fun toggleFollow() {
        if (FOLLOW in running.value) return
        val current = profile.state.value.valueOrNull ?: return
        val follow = !current.isFollowing
        profile.update { it.withFollowing(follow) }
        action(FOLLOW, onError = { profile.update { it.withFollowing(!follow) } }) {
            github.setFollowing(current.id, current.isOrganization, follow)
        }
    }

    fun setBlocked(blocked: Boolean) = action("block") {
        val path = "/user/blocks/${currentLogin()}"
        if (blocked) github.put<Unit>(path) else github.delete(path)
        isBlocked.reload()
        // Blocking somebody also ends following them.
        profile.refresh()
        showMessage(if (blocked) "Blocked ${currentLogin()}" else "Unblocked ${currentLogin()}")
    }

    fun setStatus(draft: StatusDraft, onDone: () -> Unit) = action(STATUS) {
        github.mutate(
            ChangeStatusMutation(
                emoji = draft.emoji.trim().ifEmpty { null },
                message = draft.message.trim().ifEmpty { null },
                busy = draft.isBusy,
                expiresAt = draft.expiry.at(Clock.System.now(), TimeZone.currentSystemDefault()),
                organizationId = draft.organizationId,
            ),
        )
        profile.reload()
        onDone()
    }

    fun setMembershipPublic(public: Boolean) {
        if (MEMBERSHIP in running.value) return
        membership.update { it.copy(isPublic = public) }
        action(MEMBERSHIP, onError = { membership.update { it.copy(isPublic = !public) } }) {
            val profile = currentProfile()
            val path = "/orgs/${profile.login}/public_members/${profile.viewerLogin}"
            if (public) github.put<Unit>(path) else github.delete(path)
        }
    }

    fun leave() = action(MEMBERSHIP) {
        val profile = currentProfile()
        github.delete("/orgs/${profile.login}/memberships/${profile.viewerLogin}")
        this.profile.reload()
        showMessage("You left ${profile.login}")
    }

    private suspend fun currentProfile(): Profile = profile.state.mapNotNull { it.valueOrNull }.first()

    private suspend fun currentLogin(): String = login ?: currentProfile().login

    /** People keep it in a repository named like them, organizations in the folder `profile` of one called `.github`. */
    private suspend fun loadReadme(): Readme? {
        val profile = currentProfile()
        val repo = RepoId(profile.login, if (profile.isOrganization) ".github" else profile.login)
        val endpoint = if (profile.isOrganization) "/repos/$repo/contents/profile/README.md" else "/repos/$repo/readme"
        return try {
            Readme(repo, if (profile.isOrganization) "profile" else "", github.getText(endpoint, accept = GitHubClient.ACCEPT_HTML))
        } catch (_: GitHubException.NotFound) {
            null
        }
    }

    /** One month per page. The calendar already tells in which months there is something to ask for. */
    private suspend fun loadActivity(cursor: String?): Page<ActivityMonth> {
        val loaded = contributions.state.first { it is LoadState.Failed || (it.valueOrNull?.year == _year.value && it.valueOrNull != null) }
        if (loaded is LoadState.Failed) throw loaded.error
        val months = loaded.valueOrNull!!.activeMonths
        var index = cursor?.toInt() ?: 0
        while (index < months.size) {
            val start = months[index++]
            val end = lastSecondBefore(start.plus(1, DateTimeUnit.MONTH))
            val collection = github.query(ActivityQuery(currentLogin(), start.startOfDay(), end)).user?.contributionsCollection
            val month = collection?.toMonth(start)
            if (month != null && month.entries.isNotEmpty()) return Page(listOf(month), index.toString().takeIf { index < months.size })
        }
        return Page(emptyList(), null)
    }

    companion object {
        const val STATUS = "status"
        private const val FOLLOW = "follow"
        private const val MEMBERSHIP = "membership"
    }
}

private fun ProfileQuery.Data.toProfile(): Profile {
    val owner = repositoryOwner ?: throw GitHubException.NotFound()
    return Profile(viewer.login, owner.personProfile, owner.organizationProfile)
}
