package io.github.kuucheen.bettergithub.feature.projects.list

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.CopyProjectV2Input
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateProjectV2Input
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2Order
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2OrderField
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.projects.api.toSummary
import io.github.kuucheen.bettergithub.feature.projects.graphql.CopyProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.CreateProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindProjectsQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.LinkProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.OwnerProjectListQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.RepositoryProjectListQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.UnlinkProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where a list of projects belongs. */
sealed interface ProjectPlace {
    data class InRepo(val repo: RepoId) : ProjectPlace
    data class OfOwner(val login: String) : ProjectPlace
}

enum class ProjectSort(val title: String, internal val order: ProjectV2Order) {
    Updated("Recently updated", ProjectV2Order(OrderDirection.DESC, ProjectV2OrderField.UPDATED_AT)),
    Newest("Newest", ProjectV2Order(OrderDirection.DESC, ProjectV2OrderField.CREATED_AT)),
    Oldest("Oldest", ProjectV2Order(OrderDirection.ASC, ProjectV2OrderField.CREATED_AT)),
    Title("Title", ProjectV2Order(OrderDirection.ASC, ProjectV2OrderField.TITLE)),
}

data class ProjectListFilter(
    val closed: Boolean = false,
    val templates: Boolean = false,
    val text: String = "",
    val sort: ProjectSort = ProjectSort.Updated,
) {
    internal fun toQuery(closed: Boolean = this.closed): String =
        listOfNotNull(
            if (closed) "is:closed" else "is:open", "is:template".takeIf { templates }, text.trim().ifEmpty { null },
        ).joinToString(" ")
}

/** What the list says about the place it belongs to. */
data class ProjectListInfo(
    val open: Int,
    val closed: Int,
    val owner: ProjectOwner,
    val repositoryId: String? = null,
    /** Whether the user can create projects of [owner]. Inside a repository the role there decides instead. */
    val canCreate: Boolean = false,
)

class ProjectListModel(private val place: ProjectPlace, private val github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(ProjectListFilter())
    val filter: StateFlow<ProjectListFilter> = _filter.asStateFlow()

    private val _info = MutableStateFlow<ProjectListInfo?>(null)
    val info: StateFlow<ProjectListInfo?> = _info.asStateFlow()

    val projects: Pager<ProjectSummary> = pager(ProjectSummary::id) { cursor ->
        when (place) {
            is ProjectPlace.InRepo -> repoPage(place.repo, cursor)
            is ProjectPlace.OfOwner -> ownerPage(place.login, cursor)
        }
    }

    private suspend fun repoPage(repo: RepoId, cursor: String?): Page<ProjectSummary> {
        val filter = _filter.value
        val data = github.query(
            RepositoryProjectListQuery(
                repo.owner, repo.name,
                filter.toQuery(), filter.toQuery(closed = false), filter.toQuery(closed = true),
                filter.sort.order, cursor,
            ),
        ).repository ?: throw GitHubException.NotFound()
        val owner = ProjectOwner(data.owner.id, data.owner.login, data.owner.__typename == "Organization")
        _info.value = ProjectListInfo(data.open.totalCount, data.closed.totalCount, owner, data.id)
        return Page(
            data.projectsV2.nodes.orEmpty().mapNotNull { it?.projectSummaryFields?.toSummary() },
            data.projectsV2.pageInfo.endCursor.takeIf { data.projectsV2.pageInfo.hasNextPage },
        )
    }

    private suspend fun ownerPage(login: String, cursor: String?): Page<ProjectSummary> {
        val filter = _filter.value
        val owner = github.query(
            OwnerProjectListQuery(
                login, filter.toQuery(), filter.toQuery(closed = false), filter.toQuery(closed = true), filter.sort.order, cursor,
            ),
        ).repositoryOwner ?: throw GitHubException.NotFound()
        val lists = owner.onProjectV2Owner ?: throw GitHubException.NotFound()
        _info.value = ProjectListInfo(
            open = lists.open.totalCount,
            closed = lists.closed.totalCount,
            owner = ProjectOwner(owner.id, owner.login, owner.__typename == "Organization"),
            canCreate = owner.onUser?.isViewer == true || owner.onOrganization?.viewerIsAMember == true,
        )
        return Page(
            lists.projectsV2.nodes.orEmpty().mapNotNull { it?.projectSummaryFields?.toSummary() },
            lists.projectsV2.pageInfo.endCursor.takeIf { lists.projectsV2.pageInfo.hasNextPage },
        )
    }

    private var wasOpened = false

    /** Projects may have been renamed or deleted since. With more than one page loaded, reloading would lose the user's place. */
    fun onOpen() {
        if (wasOpened && projects.state.value.items.size <= PAGE_SIZE) projects.refresh()
        wasOpened = true
    }

    fun filter(filter: ProjectListFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        projects.refresh(clear = true)
    }

    /** Creates an empty project, or a copy of [template]. */
    fun create(title: String, template: ProjectSummary?, onDone: (ProjectSummary) -> Unit) {
        val info = _info.value ?: return
        action(CREATE) {
            val project = if (template == null) {
                val input = CreateProjectV2Input(
                    ownerId = info.owner.id,
                    title = title,
                    repositoryId = Optional.presentIfNotNull(info.repositoryId),
                )
                github.mutate(CreateProjectMutation(input)).createProjectV2?.projectV2?.projectSummaryFields?.toSummary()
            } else {
                val input = CopyProjectV2Input(
                    ownerId = info.owner.id,
                    projectId = template.id,
                    title = title,
                    includeDraftIssues = Optional.present(true),
                )
                github.mutate(CopyProjectMutation(input)).copyProjectV2?.projectV2?.projectSummaryFields?.toSummary()?.also { copy ->
                    info.repositoryId?.let { linkCopy(copy, it) }
                }
            } ?: throw GitHubException.Unexpected("GitHub didn't return the new project.")
            projects.refresh()
            onDone(project)
        }
    }

    /** The copy exists even if this fails, so trying again must not create another one. */
    private suspend fun linkCopy(copy: ProjectSummary, repositoryId: String) = try {
        github.mutate(LinkProjectMutation(copy.id, repositoryId))
    } catch (e: GitHubException) {
        showMessage("Created the project, but couldn't link it: ${e.message}")
    }

    fun link(project: ProjectSummary) {
        val repositoryId = _info.value?.repositoryId ?: return
        action("link-${project.id}") {
            github.mutate(LinkProjectMutation(project.id, repositoryId))
            showMessage("Linked \"${project.title}\"")
            projects.refresh()
        }
    }

    fun unlink(project: ProjectSummary) {
        val repositoryId = _info.value?.repositoryId ?: return
        val before = projects.state.value.items
        projects.update { it - project }
        action("link-${project.id}", onError = { projects.update { before } }) {
            github.mutate(UnlinkProjectMutation(project.id, repositoryId))
            showMessage("Unlinked \"${project.title}\"")
        }
    }

    companion object {
        const val CREATE = "create"
        private const val PAGE_SIZE = 30
    }
}

/** Projects of [login] that match [query], most recently updated first. */
internal suspend fun GitHubClient.findProjects(login: String, query: String): List<ProjectSummary> =
    query(FindProjectsQuery(login, query)).repositoryOwner?.onProjectV2Owner?.projectsV2?.nodes.orEmpty()
        .mapNotNull { it?.projectSummaryFields?.toSummary() }
