package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoIssueTypesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoMilestonesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoProjectsQuery
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.issues.graphql.MyOrganizationsQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.MyRepositoriesQuery

/** A value offered by a [FilterPanel]. [value] is what ends up in the search. */
@Immutable
data class FilterOption(
    val value: String,
    val title: String = value,
    val description: String? = null,
    val avatarUrl: String? = null,
    val label: LabelUi? = null,
    val type: IssueTypeUi? = null,
)

/** The values of [filter] in [repo] that match what the user typed. */
internal suspend fun GitHubClient.filterOptions(filter: IssueFilter, repo: RepoId, search: String?): List<FilterOption> = when (filter) {
    IssueFilter.Author, IssueFilter.Assignee -> people(repo, search)
    IssueFilter.Label -> query(RepoLabelsQuery(repo.owner, repo.name, search)).repository?.labels?.nodes.orEmpty()
        .mapNotNull { it?.labelFields?.toUi() }
        .map { FilterOption(it.name, description = it.description, label = it) }
    IssueFilter.Milestone -> query(RepoMilestonesQuery(repo.owner, repo.name, search)).repository?.milestones?.nodes.orEmpty()
        .mapNotNull { it?.milestoneFields?.toUi() }
        .sortedBy { it.isClosed }
        .map { FilterOption(it.title, description = if (it.isClosed) "Closed" else null) }
    IssueFilter.Project -> projects(repo, search)
    IssueFilter.Type -> query(RepoIssueTypesQuery(repo.owner, repo.name)).repository?.issueTypes?.nodes.orEmpty()
        .mapNotNull { it?.issueTypeFields?.toUi() }
        .filter { search == null || it.name.contains(search, ignoreCase = true) }
        .map { FilterOption(it.name, description = it.description, type = it) }
}

/** Everybody can open issues, so a name that isn't among the suggestions can be used as it is. */
private suspend fun GitHubClient.people(repo: RepoId, search: String?): List<FilterOption> {
    val found = query(RepoAssigneesQuery(repo.owner, repo.name, search)).repository?.suggestedActors?.nodes.orEmpty()
        .mapNotNull { it?.actorFields?.toUi() }
        .map { FilterOption(it.login, description = it.name, avatarUrl = it.avatarUrl) }
    if (search == null) return listOf(FilterOption("@me", "Me")) + found
    val typed = search.removePrefix("@").takeIf { name -> LOGIN.matches(name) && found.none { it.value.equals(name, ignoreCase = true) } }
    return found + listOfNotNull(typed?.let { FilterOption(it) })
}

private suspend fun GitHubClient.projects(repo: RepoId, search: String?): List<FilterOption> {
    val data = query(RepoProjectsQuery(repo.owner, repo.name, search)).repository
    val own = data?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
    val ofOwner = data?.owner?.onProjectV2Owner?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
    return (own + ofOwner).distinctBy { it.id }.map { FilterOption("${it.owner}/${it.number}", it.title, "${it.owner} #${it.number}") }
}

/** Repositories the viewer worked on lately, or any other one that was typed with its owner. */
internal suspend fun GitHubClient.myRepositories(search: String?): List<FilterOption> {
    val found = query(MyRepositoriesQuery()).viewer.topRepositories.nodes.orEmpty().filterNotNull()
        .map { FilterOption(it.nameWithOwner, avatarUrl = it.owner.avatarUrl) }
        .filter { search == null || it.value.contains(search, ignoreCase = true) }
    val typed = search?.let(RepoId::parse)?.toString()?.takeIf { name -> found.none { it.value.equals(name, ignoreCase = true) } }
    return found + listOfNotNull(typed?.let { FilterOption(it) })
}

internal suspend fun GitHubClient.myOrganizations(search: String?): List<FilterOption> {
    val viewer = query(MyOrganizationsQuery()).viewer
    val organizations = viewer.organizations.nodes.orEmpty().filterNotNull().map { FilterOption(it.login, description = it.name, avatarUrl = it.avatarUrl) }
    return organizations.filter { search == null || it.value.contains(search, ignoreCase = true) || it.description?.contains(search, ignoreCase = true) == true }
}

private val LOGIN = Regex("[A-Za-z0-9][A-Za-z0-9-]*(\\[bot])?")
