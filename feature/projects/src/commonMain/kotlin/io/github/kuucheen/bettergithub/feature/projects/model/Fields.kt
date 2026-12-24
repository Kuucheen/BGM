package io.github.kuucheen.bettergithub.feature.projects.model

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2FieldType
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2SingleSelectFieldOptionColor
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

typealias FieldType = ProjectV2FieldType
typealias OptionColor = ProjectV2SingleSelectFieldOptionColor

/** The colors people can choose from, in the order github.com offers them. */
val optionColors = listOf(
    OptionColor.GRAY, OptionColor.BLUE, OptionColor.GREEN, OptionColor.YELLOW,
    OptionColor.ORANGE, OptionColor.RED, OptionColor.PINK, OptionColor.PURPLE,
)

/** One choice of a single or multi select field. */
@Immutable
data class FieldOption(val id: String, val name: String, val description: String = "", val color: OptionColor = OptionColor.GRAY)

@Immutable
data class Iteration(val id: String, val title: String, val startDate: LocalDate, val duration: Int, val isCompleted: Boolean = false) {
    /** The last day that belongs to the iteration. */
    val endDate: LocalDate get() = startDate.plus(duration - 1, DateTimeUnit.DAY)

    operator fun contains(date: LocalDate) = date in startDate..endDate
}

/** A column of the project: built in, such as labels, or added by its owners. */
@Immutable
data class ProjectField(
    val id: String,
    val name: String,
    val type: FieldType,
    val options: List<FieldOption> = emptyList(),
    /** Oldest first, including completed ones. */
    val iterations: List<Iteration> = emptyList(),
    /** Length of new iterations in days. */
    val iterationDuration: Int = 14,
    /** The number REST knows this field by. */
    val databaseId: Int? = null,
    /** Set when the values belong to the issue itself (organization wide issue fields) and not to the project. */
    val issueFieldId: String? = null,
) {
    val isCustom: Boolean get() = type in customTypes

    /** Whether the project itself defines this field, so that it can be renamed, changed and deleted here. */
    val isOwnedByProject: Boolean get() = isCustom && issueFieldId == null

    val hasOptions: Boolean get() = type == FieldType.SINGLE_SELECT || type == FieldType.MULTI_SELECT

    fun option(id: String): FieldOption? = options.firstOrNull { it.id == id }

    fun iteration(id: String): Iteration? = iterations.firstOrNull { it.id == id }

    /** How filters spell the name of this field: `Story points` becomes `story-points`. */
    val filterName: String
        get() = when (type) {
            FieldType.ASSIGNEES -> "assignee"
            FieldType.LABELS -> "label"
            FieldType.REPOSITORY -> "repo"
            else -> name.toFilterName()
        }

    companion object {
        /** The types people can create, in the order github.com offers them. */
        val customTypes = listOf(
            FieldType.TEXT, FieldType.NUMBER, FieldType.DATE, FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT, FieldType.ITERATION,
        )
    }
}

internal fun String.toFilterName(): String = trim().lowercase().replace(Regex("\\s+"), "-")

fun List<ProjectField>.byId(id: String?): ProjectField? = if (id == null) null else firstOrNull { it.id == id }

fun List<ProjectField>.ofType(type: FieldType): ProjectField? = firstOrNull { it.type == type }

/** The field a board uses for its columns when the view doesn't name one. */
val List<ProjectField>.status: ProjectField?
    get() = firstOrNull { it.type == FieldType.SINGLE_SELECT && it.name.equals("Status", ignoreCase = true) }
        ?: ofType(FieldType.SINGLE_SELECT)
