package io.github.kuucheen.bettergithub.feature.projects.model

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2StatusUpdateStatus
import kotlin.time.Instant

typealias ProjectStatus = ProjectV2StatusUpdateStatus

@Immutable
data class ProjectOwner(val id: String, val login: String, val isOrg: Boolean)

/** A project as it appears in lists. */
@Immutable
data class ProjectSummary(
    val id: String,
    val number: Int,
    val title: String,
    val description: String?,
    val owner: ProjectOwner,
    val isPublic: Boolean,
    val isClosed: Boolean,
    val isTemplate: Boolean,
    val itemCount: Int,
    val updatedAt: Instant,
    val url: String,
    /** From the latest status update. */
    val status: ProjectStatus? = null,
    val canUpdate: Boolean = false,
) {
    val route: Route get() = Route.Project(owner.login, number, owner.isOrg)
}

@Immutable
data class LinkedRepo(val id: String, val repo: RepoId)

/** A project with everything but its items. */
@Immutable
data class Project(
    val summary: ProjectSummary,
    val readme: String,
    val fields: List<ProjectField>,
    val views: List<ProjectView>,
    val repositories: List<LinkedRepo>,
    /** The login of the signed-in user, for `@me` in filters. */
    val viewer: String,
    /** The user could change this project, but the token only allows reading it. */
    val needsWriteScope: Boolean = false,
) {
    val id: String get() = summary.id
    val canUpdate: Boolean get() = summary.canUpdate && !needsWriteScope
}
