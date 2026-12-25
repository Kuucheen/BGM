package io.github.kuucheen.bettergithub.feature.pulls.list

import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoMilestonesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoProjectsQuery
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient

/** Looks up what a repository offers for the filters of its list. */
class RepoFilterSource(private val repo: RepoId, private val github: GitHubClient) {

    /** The choices that match [search], the option for "none" first. */
    suspend fun choices(filter: RepoFilter, search: String): List<RepoFilterChoice> {
        val query = search.trim().ifEmpty { null }
        val found = when (filter) {
            RepoFilter.Author -> people(query).let { people ->
                // GitHub only suggests people with access to the repository, but everybody can open pull requests.
                val typed = query?.takeIf { name -> ' ' !in name && people.none { it.value.equals(name, ignoreCase = true) } }
                people + listOfNotNull(typed?.let { RepoFilterChoice(it, it) })
            }
            RepoFilter.Assignee -> people(query)
            RepoFilter.Label -> labels(query)
            RepoFilter.Milestone -> milestones(query)
            RepoFilter.Project -> projects(query)
        }
        val none = filter.noneTitle?.takeIf { query == null }?.let { RepoFilterChoice("", it) }
        return listOfNotNull(none) + found
    }

    private suspend fun people(query: String?) = github.query(RepoAssigneesQuery(repo.owner, repo.name, query))
        .repository?.suggestedActors?.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() }
        .map { RepoFilterChoice(it.login, it.displayName, avatarUrl = it.avatarUrl, description = it.name) }

    private suspend fun labels(query: String?) = github.query(RepoLabelsQuery(repo.owner, repo.name, query))
        .repository?.labels?.nodes.orEmpty().mapNotNull { it?.labelFields }
        .map { RepoFilterChoice(it.name, it.name, color = it.color, description = it.description?.ifBlank { null }) }

    private suspend fun milestones(query: String?) = github.query(RepoMilestonesQuery(repo.owner, repo.name, query))
        .repository?.milestones?.nodes.orEmpty().mapNotNull { it?.milestoneFields?.toUi() }
        .map { RepoFilterChoice(it.title, it.title, description = "Closed".takeIf { _ -> it.isClosed }) }

    private suspend fun projects(query: String?): List<RepoFilterChoice> {
        val repository = github.query(RepoProjectsQuery(repo.owner, repo.name, query)).repository
        val ofRepo = repository?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
        val ofOwner = repository?.owner?.onProjectV2Owner?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
        return (ofRepo + ofOwner).distinctBy { it.id }
            .map { RepoFilterChoice("${it.owner}/${it.number}", it.title, description = it.owner) }
    }
}
