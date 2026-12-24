package io.github.kuucheen.bettergithub.feature.projects.model

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import kotlin.time.Instant

/** [Redacted] stands for issues and pull requests in repositories the user can't see. */
enum class ItemKind { Draft, Issue, Pull, Redacted }

/** One row or card of a project. */
@Immutable
data class ProjectItem(
    val id: String,
    val kind: ItemKind,
    val title: String,
    /** The id of the draft, issue or pull request behind this item. */
    val contentId: String? = null,
    val repo: RepoId? = null,
    val repoId: String? = null,
    val number: Int? = null,
    val state: SubjectState = SubjectState.IssueDraft,
    /** `completed`, `not planned`, `reopened` or `duplicate`. */
    val stateReason: String? = null,
    val assignees: List<Person> = emptyList(),
    val labels: List<ProjectLabel> = emptyList(),
    val milestone: ProjectMilestone? = null,
    val reviewers: List<Person> = emptyList(),
    val linkedPulls: List<LinkedSubject> = emptyList(),
    val parent: LinkedSubject? = null,
    val issueType: IssueType? = null,
    val subIssues: FieldValue.Progress? = null,
    /** Values of custom fields by field id. */
    val values: Map<String, FieldValue> = emptyMap(),
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val closedAt: Instant? = null,
    /** Whether the user may change what belongs to the issue or pull request itself, such as its labels. */
    val canEditContent: Boolean = false,
) {
    val route: Route?
        get() {
            val repo = repo ?: return null
            val number = number ?: return null
            return if (kind == ItemKind.Pull) Route.Pull(repo, number) else Route.Issue(repo, number)
        }

    fun valueOf(field: ProjectField): FieldValue? = when (field.type) {
        FieldType.TITLE -> FieldValue.Text(title)
        FieldType.ASSIGNEES -> assignees.ifEmpty { null }?.let(FieldValue::People)
        FieldType.LABELS -> labels.ifEmpty { null }?.let(FieldValue::Labels)
        FieldType.MILESTONE -> milestone?.let(FieldValue::Milestone)
        FieldType.REPOSITORY -> repo?.let(FieldValue::Repository)
        FieldType.REVIEWERS -> reviewers.ifEmpty { null }?.let(FieldValue::People)
        FieldType.LINKED_PULL_REQUESTS -> linkedPulls.ifEmpty { null }?.let(FieldValue::Pulls)
        FieldType.PARENT_ISSUE -> parent?.let(FieldValue::Parent)
        FieldType.ISSUE_TYPE -> issueType?.let(FieldValue::Type)
        FieldType.SUB_ISSUES_PROGRESS -> subIssues
        FieldType.CREATED -> createdAt?.let(FieldValue::Time)
        FieldType.UPDATED -> updatedAt?.let(FieldValue::Time)
        FieldType.CLOSED -> closedAt?.let(FieldValue::Time)
        else -> values[field.id]
    }

    /** This item after [field] was set to [value], or cleared when that is null. */
    fun with(field: ProjectField, value: FieldValue?): ProjectItem = when (field.type) {
        FieldType.TITLE -> copy(title = (value as? FieldValue.Text)?.text ?: title)
        FieldType.ASSIGNEES -> copy(assignees = (value as? FieldValue.People)?.people.orEmpty())
        FieldType.LABELS -> copy(labels = (value as? FieldValue.Labels)?.labels.orEmpty())
        FieldType.MILESTONE -> copy(milestone = (value as? FieldValue.Milestone)?.milestone)
        FieldType.PARENT_ISSUE -> copy(parent = (value as? FieldValue.Parent)?.issue)
        FieldType.ISSUE_TYPE -> copy(issueType = (value as? FieldValue.Type)?.type)
        else -> copy(values = if (value == null) values - field.id else values + (field.id to value))
    }

    /** Whether someone who may change the project can change [field] of this item. */
    fun canEdit(field: ProjectField): Boolean = when (field.type) {
        FieldType.TITLE, FieldType.ASSIGNEES -> kind == ItemKind.Draft || canEditContent
        FieldType.LABELS, FieldType.MILESTONE -> kind != ItemKind.Draft && canEditContent
        FieldType.PARENT_ISSUE, FieldType.ISSUE_TYPE -> kind == ItemKind.Issue && canEditContent
        else -> field.isCustom && kind != ItemKind.Redacted && (field.issueFieldId == null || kind == ItemKind.Issue && canEditContent)
    }
}
