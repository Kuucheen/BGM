package io.github.kuucheen.bettergithub.feature.projects.model

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LabelInfo
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Someone or something that can be assigned or asked for a review: a person, a team or a bot. */
@Immutable
data class Person(val id: String, val login: String, val avatarUrl: String?, val isTeam: Boolean = false)

@Immutable
data class ProjectLabel(val id: String, val name: String, val color: String) {
    val info get() = LabelInfo(name, color)
}

@Immutable
data class ProjectMilestone(val id: String, val title: String, val dueOn: LocalDate? = null)

/** Another issue or pull request that an item refers to. */
@Immutable
data class LinkedSubject(val id: String, val repo: RepoId, val number: Int, val title: String, val state: SubjectState)

@Immutable
data class IssueType(val id: String, val name: String, val color: OptionColor)

/** What an item has in one field. Empty fields have no value at all, never an empty one. */
@Immutable
sealed interface FieldValue {
    data class Text(val text: String) : FieldValue
    data class Number(val number: Double) : FieldValue
    data class Date(val date: LocalDate) : FieldValue

    /** The chosen options of a single or multi select field, by id. */
    data class Options(val ids: List<String>) : FieldValue {
        constructor(id: String) : this(listOf(id))
    }

    data class InIteration(val id: String) : FieldValue
    data class People(val people: List<Person>) : FieldValue
    data class Labels(val labels: List<ProjectLabel>) : FieldValue
    data class Milestone(val milestone: ProjectMilestone) : FieldValue
    data class Repository(val repo: RepoId) : FieldValue
    data class Pulls(val pulls: List<LinkedSubject>) : FieldValue
    data class Parent(val issue: LinkedSubject) : FieldValue
    data class Type(val type: IssueType) : FieldValue
    data class Progress(val completed: Int, val total: Int) : FieldValue
    data class Time(val instant: Instant) : FieldValue
}

/** [value] in words, used for searching, grouping and copying. */
fun ProjectField.textOf(value: FieldValue): String = when (value) {
    is FieldValue.Text -> value.text
    is FieldValue.Number -> formatNumber(value.number)
    is FieldValue.Date -> formatDay(value.date)
    is FieldValue.Options -> value.ids.mapNotNull { option(it)?.name }.joinToString(", ")
    is FieldValue.InIteration -> iteration(value.id)?.title.orEmpty()
    is FieldValue.People -> value.people.joinToString(", ") { it.login }
    is FieldValue.Labels -> value.labels.joinToString(", ") { it.name }
    is FieldValue.Milestone -> value.milestone.title
    is FieldValue.Repository -> "${value.repo}"
    is FieldValue.Pulls -> value.pulls.joinToString(", ") { "#${it.number}" }
    is FieldValue.Parent -> value.issue.title
    is FieldValue.Type -> value.type.name
    is FieldValue.Progress -> "${value.completed} / ${value.total}"
    is FieldValue.Time -> formatDay(value.instant.toLocalDay())
}
