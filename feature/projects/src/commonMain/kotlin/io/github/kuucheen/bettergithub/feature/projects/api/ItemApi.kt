package io.github.kuucheen.bettergithub.feature.projects.api

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.MetadataActions
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueFieldCreateOrUpdateInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueTypeColor
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2FieldValue
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2ItemArchivedState
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateProjectV2DraftIssueInput
import io.github.kuucheen.bettergithub.feature.projects.graphql.AddContentMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.AddDraftMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ArchiveItemMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ClearFieldValueMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ConvertDraftMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.CreateProjectIssueMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.DeleteItemMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.EditDraftMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ItemTextQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.MoveItemMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectItemsQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.RemoveParentMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.RenameIssueMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.RenamePullMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.RestoreItemMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.SetFieldValueMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.SetIssueFieldMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.SetParentMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.ItemFields
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem

/** The description of an item, as Markdown and rendered. */
data class ItemText(val markdown: String, val html: String)

/** Loads and changes the items of projects. */
class ItemApi(private val github: GitHubClient) {
    private val metadata = MetadataActions(github)

    suspend fun page(projectId: String, cursor: String?, archived: Boolean = false): Page<ProjectItem> {
        val state = if (archived) ProjectV2ItemArchivedState.ARCHIVED else ProjectV2ItemArchivedState.NOT_ARCHIVED
        val page = github.query(
            ProjectItemsQuery(projectId, listOf(state), cursor),
        ).node?.onProjectV2?.items ?: throw GitHubException.NotFound()
        return Page(
            page.nodes.orEmpty().mapNotNull { it?.itemFields?.toItem() },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.totalCount,
        )
    }

    suspend fun text(contentId: String): ItemText {
        val node = github.query(ItemTextQuery(contentId)).node
        return node?.onDraftIssue?.let { ItemText(it.body, it.bodyHTML) }
            ?: node?.onIssue?.let { ItemText(it.body, it.bodyHTML) }
            ?: node?.onPullRequest?.let { ItemText(it.body, it.bodyHTML) }
            ?: throw GitHubException.NotFound()
    }

    /** Sets [field] of [item] to [value], or clears it when that is null. [item] still has the old value. */
    suspend fun setValue(projectId: String, item: ProjectItem, field: ProjectField, value: FieldValue?) {
        when {
            field.issueFieldId != null -> github.mutate(
                SetIssueFieldMutation(item.content, issueFieldInput(field.issueFieldId, field.type, value)),
            )
            !field.isCustom -> setContentValue(item, field, value)
            value == null -> github.mutate(ClearFieldValueMutation(projectId, item.id, field.id))
            else -> github.mutate(SetFieldValueMutation(projectId, item.id, field.id, fieldInput(field, value)))
        }
    }

    private suspend fun setContentValue(item: ProjectItem, field: ProjectField, value: FieldValue?) {
        when (field.type) {
            FieldType.TITLE -> rename(item, (value as FieldValue.Text).text)
            FieldType.ASSIGNEES -> {
                val people = (value as? FieldValue.People)?.people.orEmpty()
                if (item.kind == ItemKind.Draft) {
                    editDraft(
                        UpdateProjectV2DraftIssueInput(draftIssueId = item.content, assigneeIds = Optional.present(people.map { it.id })),
                    )
                } else {
                    metadata.changeAssignees(item.content, item.assignees.map { it.toActor() }, people.map { it.toActor() })
                }
            }
            FieldType.LABELS -> {
                val labels = (value as? FieldValue.Labels)?.labels.orEmpty()
                metadata.changeLabels(item.content, item.labels.map { it.toUi() }, labels.map { it.toUi() })
            }
            FieldType.MILESTONE -> {
                val milestone = (value as? FieldValue.Milestone)?.milestone
                metadata.setMilestone(item.subject, milestone?.let { MilestoneUi(it.id, number = 0, title = it.title) })
            }
            FieldType.ISSUE_TYPE -> {
                val type = (value as? FieldValue.Type)?.type
                metadata.setIssueType(
                    item.content, type?.let { IssueTypeUi(it.id, it.name, IssueTypeColor.safeValueOf(it.color.rawValue)) },
                )
            }
            FieldType.PARENT_ISSUE -> {
                val parent = (value as? FieldValue.Parent)?.issue
                if (parent != null) {
                    github.mutate(SetParentMutation(parent.id, item.content))
                } else {
                    item.parent?.let { github.mutate(RemoveParentMutation(it.id, item.content)) }
                }
            }
            else -> throw GitHubException.Validation("${field.name} can't be changed here.")
        }
    }

    private suspend fun rename(item: ProjectItem, title: String) {
        when (item.kind) {
            ItemKind.Pull -> github.mutate(RenamePullMutation(item.content, title))
            ItemKind.Issue -> github.mutate(RenameIssueMutation(item.content, title))
            else -> editDraft(UpdateProjectV2DraftIssueInput(draftIssueId = item.content, title = Optional.present(title)))
        }
    }

    suspend fun editDraftText(item: ProjectItem, body: String): ItemText =
        editDraft(UpdateProjectV2DraftIssueInput(draftIssueId = item.content, body = Optional.present(body)))

    private suspend fun editDraft(input: UpdateProjectV2DraftIssueInput): ItemText {
        val draft = github.mutate(EditDraftMutation(input)).updateProjectV2DraftIssue?.draftIssue
        return ItemText(draft?.body.orEmpty(), draft?.bodyHTML.orEmpty())
    }

    suspend fun move(projectId: String, itemId: String, afterId: String?) {
        github.mutate(MoveItemMutation(projectId, itemId, afterId))
    }

    suspend fun archive(projectId: String, itemId: String) {
        github.mutate(ArchiveItemMutation(projectId, itemId))
    }

    suspend fun restore(projectId: String, itemId: String) {
        github.mutate(RestoreItemMutation(projectId, itemId))
    }

    suspend fun delete(projectId: String, itemId: String) {
        github.mutate(DeleteItemMutation(projectId, itemId))
    }

    suspend fun addDraft(projectId: String, title: String): ProjectItem =
        github.mutate(AddDraftMutation(projectId, title)).addProjectV2DraftIssue?.projectItem?.itemFields.toNewItem()

    /** Adds an existing issue or pull request. */
    suspend fun addContent(projectId: String, contentId: String): ProjectItem =
        github.mutate(AddContentMutation(projectId, contentId)).addProjectV2ItemById?.item?.itemFields.toNewItem()

    suspend fun createIssue(projectId: String, repositoryId: String, title: String, body: String): ProjectItem {
        val issue = github.mutate(CreateProjectIssueMutation(repositoryId, title, body)).createIssue?.issue
            ?: throw GitHubException.Unexpected("GitHub didn't return the new issue.")
        return addContent(projectId, issue.id)
    }

    suspend fun convertToIssue(itemId: String, repositoryId: String): ProjectItem =
        github.mutate(ConvertDraftMutation(itemId, repositoryId)).convertProjectV2DraftIssueItemToIssue?.item?.itemFields.toNewItem()

    private fun ItemFields?.toNewItem() = this?.toItem() ?: throw GitHubException.Unexpected("GitHub didn't return the item.")

    private val ProjectItem.content: String get() = contentId ?: throw GitHubException.NotFound()

    private val ProjectItem.subject: SubjectRef
        get() = SubjectRef(
            content,
            repo ?: throw GitHubException.NotFound(),
            number ?: throw GitHubException.NotFound(),
            if (kind == ItemKind.Pull) SubjectKind.PullRequest else SubjectKind.Issue,
        )
}

internal fun fieldInput(field: ProjectField, value: FieldValue): ProjectV2FieldValue = when (value) {
    is FieldValue.Text -> ProjectV2FieldValue(text = Optional.present(value.text))
    is FieldValue.Number -> ProjectV2FieldValue(number = Optional.present(value.number))
    is FieldValue.Date -> ProjectV2FieldValue(date = Optional.present("${value.date}"))
    is FieldValue.InIteration -> ProjectV2FieldValue(iterationId = Optional.present(value.id))
    is FieldValue.Options -> if (field.type == FieldType.MULTI_SELECT) {
        ProjectV2FieldValue(multiSelectOptionIds = Optional.present(value.ids))
    } else {
        ProjectV2FieldValue(singleSelectOptionId = Optional.present(value.ids.first()))
    }
    else -> throw GitHubException.Validation("${field.name} can't be changed here.")
}

private fun issueFieldInput(fieldId: String, type: FieldType, value: FieldValue?): IssueFieldCreateOrUpdateInput = when (value) {
    null -> IssueFieldCreateOrUpdateInput(fieldId = fieldId, delete = Optional.present(true))
    is FieldValue.Text -> IssueFieldCreateOrUpdateInput(fieldId = fieldId, textValue = Optional.present(value.text))
    is FieldValue.Number -> IssueFieldCreateOrUpdateInput(fieldId = fieldId, numberValue = Optional.present(value.number))
    is FieldValue.Date -> IssueFieldCreateOrUpdateInput(fieldId = fieldId, dateValue = Optional.present("${value.date}"))
    is FieldValue.Options -> if (type == FieldType.MULTI_SELECT) {
        IssueFieldCreateOrUpdateInput(fieldId = fieldId, multiSelectOptionIds = Optional.present(value.ids))
    } else {
        IssueFieldCreateOrUpdateInput(fieldId = fieldId, singleSelectOptionId = Optional.present(value.ids.first()))
    }
    else -> throw GitHubException.Validation("This field can't be changed here.")
}
