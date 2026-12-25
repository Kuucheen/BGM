package io.github.kuucheen.bettergithub.feature.copilot.spaces

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.copilot.shared.Directory
import io.github.kuucheen.bettergithub.feature.copilot.shared.Person
import io.github.kuucheen.bettergithub.feature.copilot.shared.SubjectInfo
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
internal enum class SpaceRole(val title: String, val value: String) {
    @SerialName("reader") Reader("Viewer", "reader"),
    @SerialName("writer") Writer("Editor", "writer"),
    @SerialName("admin") Admin("Admin", "admin"),
    @SerialName("no_access") None("No access", "no_access"),
}

/** Instructions and sources that Copilot Chat starts from. */
@Immutable
@Serializable
internal data class Space(
    val number: Int,
    val name: String,
    val description: String? = null,
    val generalInstructions: String? = null,
    /** What people may do who aren't collaborators. */
    val baseRole: SpaceRole = SpaceRole.None,
    val creator: Person? = null,
    val updatedAt: Instant,
    val htmlUrl: String? = null,
) {
    val isShared: Boolean get() = baseRole != SpaceRole.None
}

/** What the user can change about a Space. */
@Immutable
internal data class SpaceDraft(val name: String = "", val description: String = "", val instructions: String = "", val isShared: Boolean = false) {
    val canSave: Boolean get() = name.isNotBlank() && instructions.length <= MAX_INSTRUCTIONS

    /** Empty texts are sent too, because that is how they are removed. */
    fun body(): JsonObject = jsonBody(
        "name" to name.trim(),
        "description" to description.trim(),
        "general_instructions" to instructions.trim(),
        "base_role" to (if (isShared) SpaceRole.Reader else SpaceRole.None).value,
    )

    companion object {
        const val MAX_INSTRUCTIONS = 4000
    }
}

internal fun Space.toDraft() = SpaceDraft(name, description.orEmpty(), generalInstructions.orEmpty(), isShared)

@Serializable
internal data class ResourceResponse(val id: Long, val resourceType: String, val metadata: Metadata = Metadata()) {
    /** Which of these are set depends on the type of the resource. */
    @Serializable
    data class Metadata(
        val repositoryId: Long? = null,
        val filePath: String? = null,
        val name: String? = null,
        val text: String? = null,
        val number: Int? = null,
    )
}

/** A source of a Space. [route] opens it, if the app can. */
@Immutable
internal data class Resource(
    val id: Long,
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val route: Route? = null,
    /** The content of notes. */
    val text: String? = null,
    val state: SubjectState? = null,
)

internal suspend fun Directory.describe(resources: List<ResourceResponse>): List<Resource> = coroutineScope {
    val repositories = repositories(resources.mapNotNull { it.metadata.repositoryId }.toSet())
    resources.map { resource ->
        async {
            val repo = repositories[resource.metadata.repositoryId]
            val number = resource.metadata.number
            val subject = if (repo != null && number != null) subject(repo, number) else null
            resource.toResource(repo, subject)
        }
    }.awaitAll()
}

internal fun ResourceResponse.toResource(repo: RepoId?, subject: SubjectInfo?): Resource {
    val place = repo?.toString() ?: "A repository you can't see"
    val number = metadata.number
    return when (resourceType) {
        "repository" -> Resource(id, place, "Repository", Octicons.Repo16, repo?.let { Route.Repo(it) })
        "github_file" -> {
            val path = metadata.filePath.orEmpty()
            Resource(id, path.substringAfterLast('/').ifEmpty { "File" }, "$place · $path", Octicons.File16, repo?.let { Route.File(it, path = path) })
        }
        "github_issue" -> Resource(
            id, subject?.title ?: "Issue #$number", "$place #$number", Octicons.IssueOpened16,
            if (repo != null && number != null) Route.Issue(repo, number) else null, state = subject?.state,
        )
        "github_pull_request" -> Resource(
            id, subject?.title ?: "Pull request #$number", "$place #$number", Octicons.GitPullRequest16,
            if (repo != null && number != null) Route.Pull(repo, number) else null, state = subject?.state,
        )
        "media_content" -> Resource(id, metadata.name ?: "Image", "Image", Octicons.Image16)
        else -> Resource(id, metadata.name ?: "Text", if (resourceType == "free_text") "Note" else "Uploaded file", Octicons.Note16, text = metadata.text)
    }
}

/** Something on GitHub a link points to, that can become a source of a Space. */
internal data class LinkedResource(val repo: RepoId, val type: String, val filePath: String? = null, val number: Int? = null) {
    /** GitHub wants the number of the repository instead of its name. */
    fun body(repositoryId: Long): JsonObject = jsonBody(
        "resource_type" to type,
        "metadata" to mapOf("repository_id" to repositoryId, "file_path" to filePath, "number" to number).filterValues { it != null },
    )
}

/** Accepts links to repositories, files, issues and pull requests, and the short form `owner/name`. */
internal fun parseResource(text: String): LinkedResource? {
    val trimmed = text.trim()
    val route = GitHubLinks.parse(trimmed) ?: RepoId.parse(trimmed)?.takeIf { "://" !in trimmed }?.let { Route.Repo(it) }
    return when (route) {
        is Route.Repo -> LinkedResource(route.repo, "repository")
        is Route.File -> LinkedResource(route.repo, "github_file", filePath = route.path)
        is Route.Issue -> LinkedResource(route.repo, "github_issue", number = route.number)
        is Route.Pull -> LinkedResource(route.repo, "github_pull_request", number = route.number)
        else -> null
    }
}

internal fun noteBody(name: String, text: String): JsonObject =
    jsonBody("resource_type" to "free_text", "metadata" to mapOf("name" to name.trim().ifEmpty { "Note" }, "text" to text.trim()))

/** People have a [login], teams a [slug]. */
@Immutable
@Serializable
internal data class Collaborator(
    val id: Long,
    val role: SpaceRole = SpaceRole.Reader,
    val login: String? = null,
    val avatarUrl: String? = null,
    val slug: String? = null,
    val name: String? = null,
) {
    val isTeam: Boolean get() = login == null
    val identifier: String get() = login ?: slug ?: "$id"
}
