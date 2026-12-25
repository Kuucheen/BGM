package io.github.kuucheen.bettergithub.feature.projects.project

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CopyProjectV2Input
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateProjectV2FieldInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2Collaborator
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2CustomFieldType
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2Iteration
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2IterationFieldConfigurationInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2MultiSelectFieldOptionInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2Roles
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2SingleSelectFieldOptionInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateProjectV2FieldInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateProjectV2Input
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.projects.api.toField
import io.github.kuucheen.bettergithub.feature.projects.api.toSummary
import io.github.kuucheen.bettergithub.feature.projects.graphql.CopyProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.CreateFieldMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.DeleteFieldMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.DeleteProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.LinkProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.MarkTemplateMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.SetCollaboratorMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.UnlinkProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.UnmarkTemplateMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.UpdateFieldMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.UpdateProjectMutation
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.Person
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import io.github.kuucheen.bettergithub.feature.projects.model.today
import kotlinx.coroutines.flow.update

/** Runs a change with a key that tells which button has to show a spinner. Without `undo` nothing is on screen before it is done. */
internal typealias RunChange = (key: String, undo: (() -> Unit)?, block: suspend () -> Unit) -> Unit

/** What people can do to a project as a whole and to its fields. */
class ProjectAdmin internal constructor(
    private val github: GitHubClient,
    private val project: Loader<Project>,
    private val showMessage: (String) -> Unit,
    private val run: RunChange,
) {
    fun saveDetails(title: String, description: String, readme: String, onDone: () -> Unit) = change { id ->
        val input = UpdateProjectV2Input(
            projectId = id,
            title = Optional.present(title),
            shortDescription = Optional.present(description),
            readme = Optional.present(readme),
        )
        github.mutate(UpdateProjectMutation(input))
        project.update { it.copy(readme = readme, summary = it.summary.copy(title = title, description = description.ifBlank { null })) }
        onDone()
    }

    fun setPublic(isPublic: Boolean) = toggle({ it.copy(isPublic = isPublic) }, { it.copy(isPublic = !isPublic) }) { id ->
        github.mutate(UpdateProjectMutation(UpdateProjectV2Input(projectId = id, `public` = Optional.present(isPublic))))
    }

    fun setClosed(isClosed: Boolean) = toggle({ it.copy(isClosed = isClosed) }, { it.copy(isClosed = !isClosed) }) { id ->
        github.mutate(UpdateProjectMutation(UpdateProjectV2Input(projectId = id, closed = Optional.present(isClosed))))
        showMessage(if (isClosed) "Closed this project" else "Reopened this project")
    }

    fun setTemplate(isTemplate: Boolean) = toggle({ it.copy(isTemplate = isTemplate) }, { it.copy(isTemplate = !isTemplate) }) { id ->
        if (isTemplate) github.mutate(MarkTemplateMutation(id)) else github.mutate(UnmarkTemplateMutation(id))
    }

    private fun toggle(
        apply: (ProjectSummary) -> ProjectSummary,
        undo: (ProjectSummary) -> ProjectSummary,
        block: suspend (String) -> Unit,
    ) {
        project.update { it.copy(summary = apply(it.summary)) }
        change(undo = { project.update { it.copy(summary = undo(it.summary)) } }, block = block)
    }

    fun copy(title: String, includeDrafts: Boolean, onDone: (ProjectSummary) -> Unit) = change { id ->
        val owner = project.state.value.valueOrNull?.summary?.owner ?: throw GitHubException.NotFound()
        val input = CopyProjectV2Input(
            ownerId = owner.id, projectId = id, title = title, includeDraftIssues = Optional.present(includeDrafts),
        )
        val copy = github.mutate(CopyProjectMutation(input)).copyProjectV2?.projectV2?.projectSummaryFields?.toSummary()
            ?: throw GitHubException.Unexpected("GitHub didn't return the new project.")
        onDone(copy)
    }

    fun delete(onDone: () -> Unit) = change { id ->
        github.mutate(DeleteProjectMutation(id))
        onDone()
    }

    fun linkRepository(repo: LinkedRepo) = change { id ->
        github.mutate(LinkProjectMutation(id, repo.id))
        project.update { it.copy(repositories = it.repositories + repo) }
    }

    fun unlinkRepository(repo: LinkedRepo) = change { id ->
        github.mutate(UnlinkProjectMutation(id, repo.id))
        project.update { it.copy(repositories = it.repositories - repo) }
    }

    /** Gives a person or team a role. GitHub doesn't tell apps who has one already. */
    fun setRole(person: Person, role: ProjectV2Roles) = change { id ->
        val collaborator = if (person.isTeam) {
            ProjectV2Collaborator(role = role, teamId = Optional.present(person.id))
        } else {
            ProjectV2Collaborator(role = role, userId = Optional.present(person.id))
        }
        github.mutate(SetCollaboratorMutation(id, collaborator))
        showMessage(if (role == ProjectV2Roles.NONE) "Removed the access of ${person.login}" else "${person.login} now has access")
    }

    /** Creates [field], or saves its name, options and iterations if it exists already. */
    fun saveField(field: ProjectField, onDone: () -> Unit) = change { id ->
        val saved = if (field.id.isEmpty()) {
            github.mutate(CreateFieldMutation(createInput(id, field))).createProjectV2Field?.projectV2Field?.fieldFields
        } else {
            github.mutate(UpdateFieldMutation(updateInput(field))).updateProjectV2Field?.projectV2Field?.fieldFields
        }?.toField() ?: throw GitHubException.Unexpected("GitHub didn't return the field.")
        project.update { project ->
            val exists = project.fields.any { it.id == saved.id }
            project.copy(fields = if (exists) project.fields.map { if (it.id == saved.id) saved else it } else project.fields + saved)
        }
        onDone()
    }

    fun deleteField(field: ProjectField) = change { _ ->
        github.mutate(DeleteFieldMutation(field.id))
        project.update { project -> project.copy(fields = project.fields.filter { it.id != field.id }) }
        showMessage("Deleted \"${field.name}\"")
    }

    private fun change(undo: (() -> Unit)? = null, block: suspend (projectId: String) -> Unit) = run(KEY, undo) {
        try {
            block(project.state.value.valueOrNull?.id ?: throw GitHubException.NotFound())
        } catch (e: GitHubException.Forbidden) {
            throw GitHubException.Forbidden(e.explanation, e.missingScopes)
        }
    }

    companion object {
        const val KEY = "project"
    }
}

internal fun createInput(projectId: String, field: ProjectField) = CreateProjectV2FieldInput(
    projectId = projectId,
    name = field.name,
    dataType = ProjectV2CustomFieldType.safeValueOf(field.type.rawValue),
    singleSelectOptions = Optional.presentIfNotNull(field.singleSelectInput()),
    multiSelectOptions = Optional.presentIfNotNull(field.multiSelectInput()),
    iterationConfiguration = Optional.presentIfNotNull(field.iterationInput()),
)

internal fun updateInput(field: ProjectField) = UpdateProjectV2FieldInput(
    fieldId = field.id,
    name = Optional.present(field.name),
    singleSelectOptions = Optional.presentIfNotNull(field.singleSelectInput()),
    multiSelectOptions = Optional.presentIfNotNull(field.multiSelectInput()),
    iterationConfiguration = Optional.presentIfNotNull(field.iterationInput()),
)

// Options and iterations have to be sent completely and with their ids, otherwise items lose their values.

private fun ProjectField.singleSelectInput() = options.takeIf { type == FieldType.SINGLE_SELECT }?.map {
    ProjectV2SingleSelectFieldOptionInput(it.color, it.description, Optional.presentIfNotNull(it.id.ifEmpty { null }), it.name)
}

private fun ProjectField.multiSelectInput() = options.takeIf { type == FieldType.MULTI_SELECT }?.map {
    ProjectV2MultiSelectFieldOptionInput(it.color, it.description, Optional.presentIfNotNull(it.id.ifEmpty { null }), it.name)
}

private fun ProjectField.iterationInput(): ProjectV2IterationFieldConfigurationInput? {
    if (type != FieldType.ITERATION) return null
    return ProjectV2IterationFieldConfigurationInput(
        duration = iterationDuration,
        startDate = "${iterations.firstOrNull()?.startDate ?: today()}",
        iterations = iterations.map { ProjectV2Iteration(
            it.duration, Optional.presentIfNotNull(it.id.ifEmpty { null }), "${it.startDate}", it.title,
        ) },
    )
}
