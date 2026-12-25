package io.github.kuucheen.bettergithub.feature.projects.api

import io.github.kuucheen.bettergithub.core.conversation.ActorKind
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.IssueTypeFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.LabelFields
import io.github.kuucheen.bettergithub.core.conversation.graphql.fragment.MilestoneFields
import io.github.kuucheen.bettergithub.core.conversation.issueSubjectState
import io.github.kuucheen.bettergithub.core.conversation.pullSubjectState
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.ItemFields
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.IssueType
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedSubject
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.Person
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectLabel
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectMilestone
import io.github.kuucheen.bettergithub.feature.projects.model.toLocalDay
import kotlinx.datetime.LocalDate
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubject as ConversationSubject

internal fun ItemFields.toItem(): ProjectItem {
    val item = content?.onIssue?.let { toIssue(it) }
        ?: content?.onPullRequest?.let { toPull(it) }
        ?: content?.onDraftIssue?.let { toDraft(it) }
        ?: ProjectItem(id, ItemKind.Redacted, "You don't have permission to access this item")
    return item.copy(values = values(), createdAt = createdAt, updatedAt = updatedAt)
}

private fun ItemFields.toDraft(draft: ItemFields.OnDraftIssue) = ProjectItem(
    id = id,
    kind = ItemKind.Draft,
    title = draft.title,
    contentId = draft.id,
    assignees = draft.assignees.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi()?.toPerson() },
)

private fun ItemFields.toIssue(issue: ItemFields.OnIssue): ProjectItem {
    val subject = issue.issueReference
    return ProjectItem(
        id = id,
        kind = ItemKind.Issue,
        title = subject.title,
        contentId = subject.id,
        repo = RepoId(subject.repository.owner.login, subject.repository.name),
        repoId = subject.repository.id,
        number = subject.number,
        state = issueSubjectState(subject.issueState, subject.issueStateReason),
        stateReason = subject.issueStateReason?.rawValue?.lowercase()?.replace('_', ' '),
        assignees = issue.assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi()?.toPerson() },
        labels = issue.labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toLabel() },
        milestone = issue.milestone?.milestoneFields?.toMilestone(),
        linkedPulls = issue.closedByPullRequestsReferences?.nodes.orEmpty().mapNotNull { it?.pullReference?.toUi()?.toLinked() },
        parent = issue.parent?.issueReference?.toUi()?.toLinked(),
        issueType = issue.issueType?.issueTypeFields?.toType(),
        subIssues = issue.subIssuesSummary.takeIf { it.total > 0 }?.let { FieldValue.Progress(it.completed, it.total) },
        closedAt = issue.closedAt,
        canEditContent = issue.viewerCanLabel,
    )
}

private fun ItemFields.toPull(pull: ItemFields.OnPullRequest): ProjectItem {
    val subject = pull.pullReference
    val requested = pull.reviewRequests?.nodes.orEmpty().mapNotNull { it?.requestedReviewer?.reviewerFields?.toUi() }
    val reviewed = pull.latestReviews?.nodes.orEmpty().mapNotNull { it?.author?.actorFields?.toUi() }
    return ProjectItem(
        id = id,
        kind = ItemKind.Pull,
        title = subject.title,
        contentId = subject.id,
        repo = RepoId(subject.repository.owner.login, subject.repository.name),
        repoId = subject.repository.id,
        number = subject.number,
        state = pullSubjectState(subject.pullState, subject.isDraft, subject.isInMergeQueue),
        assignees = pull.assignedActors.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi()?.toPerson() },
        labels = pull.labels?.nodes.orEmpty().mapNotNull { it?.labelFields?.toLabel() },
        milestone = pull.milestone?.milestoneFields?.toMilestone(),
        reviewers = (requested + reviewed).map { it.toPerson() }.distinctBy { it.id },
        closedAt = pull.closedAt,
        canEditContent = pull.viewerCanLabel,
    )
}

/** Values of custom fields. Everything else is part of the content. */
private fun ItemFields.values(): Map<String, FieldValue> = fieldValues.nodes.orEmpty().mapNotNull { node ->
    val value = node?.toValue() ?: return@mapNotNull null
    val field = value.first ?: return@mapNotNull null
    value.second?.let { field to it }
}.toMap()

private fun ItemFields.Node8.toValue(): Pair<String?, FieldValue?>? {
    onProjectV2ItemFieldTextValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to textValue(text) }
    onProjectV2ItemFieldNumberValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to number?.let(FieldValue::Number) }
    onProjectV2ItemFieldDateValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to dateValue(date) }
    onProjectV2ItemFieldSingleSelectValue?.run {
        return `field`.fieldId.onProjectV2FieldCommon?.id to optionsValue(listOfNotNull(optionId))
    }
    onProjectV2ItemFieldMultiSelectValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to optionsValue(options?.map { it.id }) }
    onProjectV2ItemFieldIterationValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to FieldValue.InIteration(iterationId) }
    onProjectV2ItemIssueFieldValue?.run { return `field`.fieldId.onProjectV2FieldCommon?.id to issueFieldValue?.toValue() }
    return null
}

private fun ItemFields.IssueFieldValue.toValue(): FieldValue? = onIssueFieldTextValue?.let { textValue(it.text) }
    ?: onIssueFieldNumberValue?.let { FieldValue.Number(it.number) }
    ?: onIssueFieldDateValue?.let { dateValue(it.date) }
    ?: onIssueFieldSingleSelectValue?.optionId?.let { FieldValue.Options(it) }
    ?: onIssueFieldMultiSelectValue?.let { value -> optionsValue(value.options.map { it.id }) }

private fun textValue(text: String?): FieldValue? = text?.ifEmpty { null }?.let(FieldValue::Text)

private fun dateValue(date: String?): FieldValue? = date?.let { FieldValue.Date(LocalDate.parse(it.take(ISO_DATE_LENGTH))) }

private fun optionsValue(ids: List<String>?): FieldValue? = ids?.ifEmpty { null }?.let { FieldValue.Options(it) }

internal fun ActorUi.toPerson() = Person(id, login, avatarUrl, isTeam = kind == ActorKind.Team)

internal fun Person.toActor() = ActorUi(id, login, null, avatarUrl, "", if (isTeam) ActorKind.Team else ActorKind.User)

internal fun ProjectLabel.toUi() = LabelUi(id, name, color)

internal fun LabelUi.toLabel() = ProjectLabel(id, name, color)

private fun LabelFields.toLabel() = ProjectLabel(id, name, color)

private fun MilestoneFields.toMilestone() = ProjectMilestone(id, title, dueOn?.toLocalDay())

private fun IssueTypeFields.toType() = IssueType(id, name, OptionColor.safeValueOf(color.rawValue))

internal fun ConversationSubject.toLinked() = LinkedSubject(id, repo, number, title, state)

internal fun LinkedSubject.toUi() = ConversationSubject(id, repo, number, title, "", state, isPullRequest = state in pullStates)

private val pullStates = setOf(
    SubjectState.PullOpen, SubjectState.PullDraft, SubjectState.PullClosed, SubjectState.PullMerged, SubjectState.PullQueued,
)
