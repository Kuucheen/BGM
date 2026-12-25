package io.github.kuucheen.bettergithub.feature.projects.view

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.feature.projects.filter.ProjectFilter
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectView
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.model.byId
import io.github.kuucheen.bettergithub.feature.projects.model.status
import kotlinx.datetime.LocalDate

/** A column of a board. Its [lanes] are the groups of the view, or a single one when it isn't grouped. */
@Immutable
data class BoardColumn(val group: ItemGroup, val lanes: List<ItemGroup>)

/** Everything a view shows, ready to be drawn. */
@Immutable
data class ViewContent(
    val visibleFields: List<ProjectField>,
    val columnField: ProjectField?,
    val groupField: ProjectField?,
    val sliceField: ProjectField?,
    val sumFields: List<ProjectField>,
    val startField: ProjectField?,
    val targetField: ProjectField?,
    /** Only for boards. */
    val columns: List<BoardColumn>,
    /** Only for tables and roadmaps. */
    val groups: List<ItemGroup>,
    val slices: List<Slice>,
    val count: Int,
    /** Names in the filter that belong to no field. */
    val unknownNames: List<String>,
    /** What a new item needs so that the filter doesn't hide it. */
    val impliedValues: Map<ProjectField, FieldValue>,
)

/** Applies the filter, slice, order and grouping of [view] to [items]. */
internal fun contentOf(
    view: ProjectView,
    fields: List<ProjectField>,
    items: List<ProjectItem>,
    slice: String?,
    viewer: String?,
    today: LocalDate,
): ViewContent {
    val arrangement = view.arrangement
    val filter = ProjectFilter(view.filter, fields, viewer, today)
    val filtered = if (filter.isEmpty) items else items.filter(filter::matches)
    val sliceField = fields.byId(arrangement.sliceBy)
    val sliced = if (sliceField == null || slice == null) filtered else filtered.filter { it.isInSlice(sliceField, slice) }
    val sorted = sliced.sortedBy(arrangement.sortBy, fields)
    val isBoard = view.layout == ViewLayout.BOARD_LAYOUT
    val columnField = if (isBoard) fields.byId(arrangement.columnsBy)?.takeIf { it.type in columnTypes } ?: fields.status else null
    val groupField = fields.byId(arrangement.groupBy)?.takeIf { it.id != columnField?.id }
    val dates = roadmapFields(fields, arrangement.startField, arrangement.targetField)
    return ViewContent(
        visibleFields = view.visibleFields.mapNotNull(fields::byId),
        columnField = columnField,
        groupField = groupField,
        sliceField = sliceField,
        sumFields = fields.filter { it.id in arrangement.sums && it.type == FieldType.NUMBER },
        startField = dates.first,
        targetField = dates.second,
        columns = if (isBoard) sorted.groupedBy(columnField, forBoard = true).map { BoardColumn(
            it, it.items.groupedBy(groupField),
        ) } else emptyList(),
        groups = if (isBoard) emptyList() else sorted.groupedBy(groupField),
        slices = sliceField?.let(filtered::slicesBy).orEmpty(),
        count = sorted.size,
        unknownNames = filter.unknownNames,
        impliedValues = filter.impliedValues(),
    )
}

/** The fields a roadmap starts and ends its bars with. What isn't chosen is guessed from types and names. */
internal fun roadmapFields(fields: List<ProjectField>, start: String?, target: String?): Pair<ProjectField?, ProjectField?> {
    val dates = fields.filter { it.type == FieldType.DATE }
    val fallback = fields.firstOrNull { it.type == FieldType.ITERATION }
    fun named(vararg words: String) = dates.firstOrNull { field -> words.any { field.name.contains(it, ignoreCase = true) } }
    val guessedStart = named("start", "begin") ?: fallback ?: dates.firstOrNull()
    val guessedTarget = named("target", "end", "due", "finish") ?: fallback ?: dates.lastOrNull()
    return (fields.byId(start) ?: guessedStart) to (fields.byId(target) ?: guessedTarget)
}

/** This list after the item was put behind the one with the id [afterId], or first when that is null. */
internal fun List<ProjectItem>.moved(itemId: String, afterId: String?): List<ProjectItem> {
    val item = firstOrNull { it.id == itemId } ?: return this
    if (itemId == afterId) return this
    val rest = filter { it.id != itemId }
    return rest.toMutableList().apply { add(rest.indexOfFirst { it.id == afterId } + 1, item) }
}

/** The id of the item in front of [itemId], or null if it is the first one. */
internal fun List<ProjectItem>.idBefore(itemId: String): String? = getOrNull(indexOfFirst { it.id == itemId } - 1)?.id
