package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.Person
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectLabel
import kotlinx.datetime.LocalDate

internal val statusField = ProjectField(
    "status", "Status", FieldType.SINGLE_SELECT,
    listOf(FieldOption("todo", "Todo"), FieldOption("doing", "In progress"), FieldOption("done", "Done")),
)
internal val pointsField = ProjectField("points", "Story points", FieldType.NUMBER)
internal val dueField = ProjectField("due", "Due date", FieldType.DATE)
internal val startField = ProjectField("start", "Start date", FieldType.DATE)
internal val sprintField = ProjectField(
    "sprint", "Sprint", FieldType.ITERATION,
    iterations = listOf(
        Iteration("s1", "Sprint 1", LocalDate(2026, 3, 2), 14, isCompleted = true),
        Iteration("s2", "Sprint 2", LocalDate(2026, 3, 16), 14),
        Iteration("s3", "Sprint 3", LocalDate(2026, 3, 30), 14),
    ),
)
internal val labelsField = ProjectField("labels", "Labels", FieldType.LABELS)
internal val assigneesField = ProjectField("assignees", "Assignees", FieldType.ASSIGNEES)
internal val sampleFields = listOf(
    ProjectField(
        "title", "Title", FieldType.TITLE,
    ), assigneesField, statusField, pointsField, startField, dueField, sprintField, labelsField,
    ProjectField("repo", "Repository", FieldType.REPOSITORY),
)

/** Within Sprint 2. */
internal val sampleToday = LocalDate(2026, 3, 18)

internal fun item(
    id: String,
    title: String = "Item $id",
    status: String? = null,
    points: Double? = null,
    due: LocalDate? = null,
    start: LocalDate? = null,
    sprint: String? = null,
    labels: List<String> = emptyList(),
    assignees: List<String> = emptyList(),
    kind: ItemKind = ItemKind.Issue,
    state: SubjectState = SubjectState.IssueOpen,
) = ProjectItem(
    id = id,
    kind = kind,
    title = title,
    contentId = "content-$id",
    repo = if (kind == ItemKind.Draft) null else RepoId("octo", "app"),
    number = if (kind == ItemKind.Draft) null else id.hashCode() % 1000,
    state = state,
    assignees = assignees.map { Person("id-$it", it, null) },
    labels = labels.map { ProjectLabel("id-$it", it, "d73a4a") },
    canEditContent = true,
    values = listOfNotNull(
        status?.let { "status" to FieldValue.Options(it) },
        points?.let { "points" to FieldValue.Number(it) },
        due?.let { "due" to FieldValue.Date(it) },
        start?.let { "start" to FieldValue.Date(it) },
        sprint?.let { "sprint" to FieldValue.InIteration(it) },
    ).toMap(),
)
