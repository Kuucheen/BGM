package io.github.kuucheen.bettergithub.feature.profile.people

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.profile.PersonItem
import io.github.kuucheen.bettergithub.feature.profile.PersonRow
import io.github.kuucheen.bettergithub.feature.profile.graphql.FollowersQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.FollowingQuery
import io.github.kuucheen.bettergithub.feature.profile.graphql.OrganizationsQuery
import io.github.kuucheen.bettergithub.feature.profile.repos.titleWithCount
import io.github.kuucheen.bettergithub.feature.profile.setFollowing
import io.github.kuucheen.bettergithub.feature.profile.toItem
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

enum class PersonListKind(val title: String) { Followers("Followers"), Following("Following"), Organizations("Organizations") }

/** Who follows somebody, whom they follow, or the organizations they belong to. */
class PersonListModel(private val login: String, private val kind: PersonListKind, private val github: GitHubClient) : ScreenModel() {
    val people: Pager<PersonItem> = pager(PersonItem::id) { cursor ->
        when (kind) {
            PersonListKind.Followers -> {
                val page = github.query(FollowersQuery(login, cursor)).user?.followers ?: throw GitHubException.NotFound()
                Page(page.nodes.orEmpty().mapNotNull { it?.personFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
            }
            PersonListKind.Following -> {
                val page = github.query(FollowingQuery(login, cursor)).user?.following ?: throw GitHubException.NotFound()
                Page(page.nodes.orEmpty().mapNotNull { it?.personFields?.toItem() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
            }
            PersonListKind.Organizations -> {
                val page = github.query(OrganizationsQuery(login, cursor)).user?.organizations ?: throw GitHubException.NotFound()
                val organizations = page.nodes.orEmpty().mapNotNull { it?.organizationFields?.toItem() }
                Page(organizations, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
            }
        }
    }

    fun toggleFollow(person: PersonItem) {
        if (person.id in running.value) return
        people.showFollowing(person, !person.isFollowing)
        action(person.id, onError = { people.showFollowing(person, person.isFollowing) }) { github.setFollowing(person, !person.isFollowing) }
    }
}

internal fun Pager<PersonItem>.showFollowing(person: PersonItem, following: Boolean) =
    update { people -> people.map { if (it.id == person.id) it.copy(isFollowing = following) else it } }

@Composable
fun PersonListScreen(login: String, kind: PersonListKind, model: PersonListModel = koinViewModel { parametersOf(login, kind) }) {
    val navigator = LocalNavigator.current
    val state by model.people.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar(titleWithCount(kind.title, state.totalCount), subtitle = login, onBack = navigator::back)
        PagedList(
            pager = model.people,
            key = { it.id },
            empty = {
                when (kind) {
                    PersonListKind.Followers -> Blankslate("$login doesn't have any followers yet", icon = Octicons.People24)
                    PersonListKind.Following -> Blankslate("$login isn't following anybody", icon = Octicons.People24)
                    PersonListKind.Organizations -> Blankslate("$login isn't a public member of any organization", icon = Octicons.Organization24)
                }
            },
        ) { PersonRow(it, model::toggleFollow) }
    }
}
