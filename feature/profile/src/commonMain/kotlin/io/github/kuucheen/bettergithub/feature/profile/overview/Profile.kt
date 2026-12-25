package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.OrganizationProfile
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.PersonProfile
import io.github.kuucheen.bettergithub.feature.profile.repos.LanguageOption
import kotlinx.serialization.Serializable

/** What the profile page shows about a person or an organization; exactly one of the two is set. */
@Immutable
data class Profile(val viewerLogin: String, val person: PersonProfile? = null, val organization: OrganizationProfile? = null) {
    val id: String get() = person?.id ?: organization!!.id
    val login: String get() = person?.login ?: organization!!.login
    val isOrganization: Boolean get() = organization != null
    val isFollowing: Boolean get() = person?.viewerIsFollowing ?: organization!!.viewerIsFollowing

    fun withFollowing(following: Boolean): Profile = copy(
        person = person?.let { it.copy(viewerIsFollowing = following, followers = it.followers.changedBy(if (following) 1 else -1)) },
        organization = organization?.copy(viewerIsFollowing = following),
    )

    private fun PersonProfile.Followers.changedBy(change: Int) = copy(totalCount = totalCount + change)
}

/** What GraphQL doesn't tell, or only with additional permissions. */
@Serializable
data class PublicProfile(val email: String? = null, val followers: Int = 0)

/** The user's own membership in an organization. */
data class Membership(val isOwner: Boolean, val isPublic: Boolean)

@Serializable
internal data class MembershipResponse(val state: String = "", val role: String = "")

data class Readme(val repo: RepoId, val path: String, val html: String)

/** The first `@login` in a text such as the company on a profile. */
internal fun mentionedLogin(text: String): String? = Regex("@([A-Za-z0-9-]+)").find(text)?.groupValues?.get(1)

/** The address of a website as people read it, without `https://` and a slash at the end. */
internal fun displayAddress(url: String): String = url.substringAfter("://").removePrefix("www.").removeSuffix("/")

/** The languages most of the [repositories] use, the most common one first. */
internal fun topLanguages(repositories: List<OrganizationProfile.PrimaryLanguage?>): List<LanguageOption> = repositories
    .filterNotNull()
    .groupingBy { LanguageOption(it.name, it.color) }
    .eachCount()
    .entries.sortedByDescending { it.value }
    .take(5)
    .map { it.key }
