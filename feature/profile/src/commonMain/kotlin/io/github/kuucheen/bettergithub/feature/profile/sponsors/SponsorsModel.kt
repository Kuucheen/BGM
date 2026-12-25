package io.github.kuucheen.bettergithub.feature.profile.sponsors

import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.graphql.SponsorListQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.SponsoringListQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.SponsorsOverviewQuery
import io.github.kuucheen.bettergithub.feature.profile.people.showFollowing
import io.github.kuucheen.bettergithub.feature.profile.setFollowing
import io.github.kuucheen.bettergithub.feature.profile.toItem
import kotlinx.coroutines.flow.map

/** Who sponsors [login], whom they sponsor, and what they offer to sponsors. */
class SponsorsModel(private val login: String, private val github: GitHubClient) : ScreenModel() {
    val overview: Loader<SponsorsOverviewQuery.RepositoryOwner> = loader {
        github.cachedQuery(SponsorsOverviewQuery(login)).map { cached ->
            Cached(cached.value.repositoryOwner ?: throw GitHubException.NotFound(), cached.isFresh)
        }
    }

    val sponsors: Pager<PersonItem> = pager(PersonItem::id) { cursor ->
        val page = github.query(SponsorListQuery(login, cursor)).repositoryOwner?.onSponsorable?.sponsors ?: throw GitHubException.NotFound()
        val people = page.nodes.orEmpty().mapNotNull { it?.personFields?.toItem() ?: it?.organizationFields?.toItem() }
        Page(people, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    val sponsoring: Pager<PersonItem> = pager(PersonItem::id) { cursor ->
        val page = github.query(SponsoringListQuery(login, cursor)).repositoryOwner?.onSponsorable?.sponsoring ?: throw GitHubException.NotFound()
        val people = page.nodes.orEmpty().mapNotNull { it?.personFields?.toItem() ?: it?.organizationFields?.toItem() }
        Page(people, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    fun toggleFollow(person: PersonItem) {
        if (person.id in running.value) return
        val show = { following: Boolean -> listOf(sponsors, sponsoring).forEach { it.showFollowing(person, following) } }
        show(!person.isFollowing)
        action(person.id, onError = { show(person.isFollowing) }) { github.setFollowing(person, !person.isFollowing) }
    }
}
