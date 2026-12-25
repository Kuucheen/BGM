package io.github.kuucheen.bettergithub.feature.projects.api

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectDetailsQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.FieldFields
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.IssueFieldSource
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.IterationFields
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.ProjectSummaryFields
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.ViewFields
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectView
import io.github.kuucheen.bettergithub.feature.projects.model.SortKey
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import kotlinx.datetime.LocalDate

internal fun ProjectSummaryFields.toSummary() = ProjectSummary(
    id = id,
    number = number,
    title = title,
    description = shortDescription?.trim()?.ifEmpty { null },
    owner = ProjectOwner(owner.id, owner.onRepositoryOwner?.login.orEmpty(), owner.__typename == "Organization"),
    isPublic = `public`,
    isClosed = closed,
    isTemplate = template,
    itemCount = items.totalCount,
    updatedAt = updatedAt,
    url = url,
    status = statusUpdates.nodes?.firstOrNull()?.status,
    canUpdate = viewerCanUpdate,
)

/** Null when the project doesn't exist or isn't visible to the user. */
internal fun ProjectDetailsQuery.Data.toProject(): Project? {
    val project = repositoryOwner?.onProjectV2Owner?.projectV2 ?: return null
    return Project(
        summary = project.projectSummaryFields.toSummary(),
        readme = project.readme.orEmpty(),
        fields = project.fields.nodes.orEmpty().mapNotNull { it?.fieldFields?.toField() },
        views = project.views.nodes.orEmpty().mapNotNull { it?.viewFields?.toView() },
        repositories = project.repositories.nodes.orEmpty().mapNotNull { repo ->
            repo?.let { LinkedRepo(it.id, RepoId(it.owner.login, it.name)) }
        },
        viewer = viewer.login,
    )
}

/** Null for kinds of fields that were added to GitHub after this version of the app. */
internal fun FieldFields.toField(): ProjectField? {
    val common = onProjectV2FieldCommon ?: return null
    val source = onProjectV2Field?.issueField?.issueFieldSource
        ?: onProjectV2SingleSelectField?.issueField?.issueFieldSource
        ?: onProjectV2MultiSelectField?.issueField?.issueFieldSource
    val iterations = onProjectV2IterationField?.configuration
    return ProjectField(
        id = common.id,
        name = common.name,
        type = common.dataType,
        // The values of an organization's fields refer to the organization's options, not to those of the project.
        options = source?.options()?.ifEmpty { null }
            ?: onProjectV2SingleSelectField?.options?.map { FieldOption(it.id, it.name, it.description, it.color) }
            ?: onProjectV2MultiSelectField?.multiSelectOptions?.map { FieldOption(it.id, it.name, it.description, it.color) }
            ?: emptyList(),
        iterations = iterations?.run {
            completedIterations.map { it.iterationFields.toIteration(isCompleted = true) } +
                this.iterations.map { it.iterationFields.toIteration(isCompleted = false) }
        }.orEmpty().sortedBy { it.startDate },
        iterationDuration = iterations?.duration ?: DEFAULT_ITERATION_DAYS,
        issueFieldId = source?.onNode?.id,
    )
}

private fun IssueFieldSource.options(): List<FieldOption> =
    onIssueFieldSingleSelect?.options?.map { it.issueFieldOptionFields }
        .orEmpty()
        .plus(onIssueFieldMultiSelect?.options?.map { it.issueFieldOptionFields }.orEmpty())
        .map { FieldOption(it.id, it.name, it.description.orEmpty(), OptionColor.safeValueOf(it.color.rawValue)) }

private fun IterationFields.toIteration(isCompleted: Boolean) =
    Iteration(id, title, LocalDate.parse(startDate.take(ISO_DATE_LENGTH)), duration, isCompleted)

internal fun ViewFields.toView() = ProjectView(
    id = id,
    number = number,
    name = name,
    layout = layout,
    filter = filter.orEmpty(),
    visibleFields = configuration.visibleFields.nodes.orEmpty().mapNotNull { it?.fieldId?.onProjectV2FieldCommon?.id },
    arrangement = ViewArrangement(
        groupBy = groupByFields?.nodes?.firstOrNull()?.fieldId?.onProjectV2FieldCommon?.id,
        columnsBy = verticalGroupByFields?.nodes?.firstOrNull()?.fieldId?.onProjectV2FieldCommon?.id,
        sortBy = sortByFields?.nodes.orEmpty().mapNotNull { sort ->
            val field = sort?.`field`?.fieldId?.onProjectV2FieldCommon?.id ?: return@mapNotNull null
            SortKey(field, descending = sort.direction == OrderDirection.DESC)
        },
    ),
)

private const val DEFAULT_ITERATION_DAYS = 14
internal const val ISO_DATE_LENGTH = 10
