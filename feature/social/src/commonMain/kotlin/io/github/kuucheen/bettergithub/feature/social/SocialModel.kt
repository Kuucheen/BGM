package io.github.kuucheen.bettergithub.feature.social

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.social.graphql.ForksQuery
import io.github.kuucheen.bettergithub.feature.social.graphql.StargazersQuery
import io.github.kuucheen.bettergithub.feature.social.graphql.WatchersQuery
import io.github.kuucheen.bettergithub.feature.social.graphql.fragment.PersonRow

enum class PeopleKind(val title: String) { Stargazers("Stargazers"), Watchers("Watchers") }

class PeopleModel(private val repo: RepoId, private val kind: PeopleKind, private val github: GitHubClient) : ScreenModel() {
    val people: Pager<UserSummary> = pager(UserSummary::login) { cursor ->
        when (kind) {
            PeopleKind.Stargazers -> {
                val repository = github.query(StargazersQuery(repo.owner, repo.name, cursor)).repository ?: throw GitHubException.NotFound()
                val page = repository.stargazers
                // The list is empty for people without write access, but the number of stars is public.
                Page(page.nodes.orEmpty().mapNotNull { it?.personRow?.toSummary() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, repository.stargazerCount)
            }
            PeopleKind.Watchers -> {
                val page = github.query(WatchersQuery(repo.owner, repo.name, cursor)).repository?.watchers ?: throw GitHubException.NotFound()
                Page(page.nodes.orEmpty().mapNotNull { it?.personRow?.toSummary() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
            }
        }
    }
}

class ForksModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val forks: Pager<RepoSummary> = pager({ it.repo }) { cursor ->
        val page = github.query(ForksQuery(repo.owner, repo.name, cursor)).repository?.forks ?: throw GitHubException.NotFound()
        Page(page.nodes.orEmpty().mapNotNull { it?.toSummary() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }
}

private fun PersonRow.toSummary() = UserSummary(login, name, avatarUrl, bio)

private fun ForksQuery.Node.toSummary() = RepoSummary(
    repo = RepoId(owner.login, name),
    description = description,
    isPrivate = isPrivate,
    isArchived = isArchived,
    language = primaryLanguage?.name,
    languageColor = primaryLanguage?.color,
    stars = stargazerCount,
    forks = forkCount,
    updatedAt = pushedAt,
    ownerAvatarUrl = owner.avatarUrl,
)
