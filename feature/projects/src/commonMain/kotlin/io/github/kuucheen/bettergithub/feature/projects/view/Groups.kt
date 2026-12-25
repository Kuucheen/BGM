package io.github.kuucheen.bettergithub.feature.projects.view

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.SortKey
import io.github.kuucheen.bettergithub.feature.projects.model.byId
import io.github.kuucheen.bettergithub.feature.projects.model.textOf

/** Items that have the same [value] in the field they are grouped by. */
@Immutable
data class ItemGroup(
    val key: String,
    val title: String,
    /** Null for the items without a value, and when nothing is grouped. */
    val value: FieldValue?,
    val items: List<ProjectItem>,
    val option: FieldOption? = null,
    val iteration: Iteration? = null,
)

internal const val NO_VALUE = ""

/** Fields whose values can head a group or slice. */
internal val groupableTypes = setOf(
    FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT, FieldType.ITERATION, FieldType.ASSIGNEES, FieldType.MILESTONE, FieldType.REPOSITORY,
    FieldType.PARENT_ISSUE, FieldType.ISSUE_TYPE, FieldType.TEXT, FieldType.NUMBER, FieldType.DATE,
)
internal val sliceableTypes = groupableTypes + FieldType.LABELS
internal val columnTypes = setOf(FieldType.SINGLE_SELECT, FieldType.ITERATION)

/**
 * Splits these items by their value in [field], in the order of that field's values.
 *
 * With [forBoard], options and coming iterations without items are included, and items without a value come first.
 */
internal fun List<ProjectItem>.groupedBy(field: ProjectField?, forBoard: Boolean = false): List<ItemGroup> {
    if (field == null) return listOf(ItemGroup(NO_VALUE, "", null, this))
    val byKey = groupBy { item -> item.valueOf(field)?.let { field.keyOf(it) } ?: NO_VALUE }
    val values = (if (forBoard) field.possibleValues() else emptyList()) + mapNotNull { it.valueOf(field) }
    val groups = values.distinctBy(field::keyOf).sortedWith(field.valueOrder()).map { field.group(it, byKey[field.keyOf(it)].orEmpty()) }
    val without = byKey[NO_VALUE]?.let { ItemGroup(NO_VALUE, "No ${field.name}", null, it) } ?: return groups
    return if (forBoard) listOf(without) + groups else groups + without
}

private fun ProjectField.group(value: FieldValue, items: List<ProjectItem>) = ItemGroup(
    key = keyOf(value),
    title = textOf(value),
    value = value,
    items = items,
    option = (value as? FieldValue.Options)?.ids?.singleOrNull()?.let(::option),
    iteration = (value as? FieldValue.InIteration)?.let { iteration(it.id) },
)

private fun ProjectField.possibleValues(): List<FieldValue> =
    options.map { FieldValue.Options(it.id) } + iterations.filter { !it.isCompleted }.map { FieldValue.InIteration(it.id) }

/** Identifies [value] among the values of this field. */
internal fun ProjectField.keyOf(value: FieldValue): String = when (value) {
    is FieldValue.Options -> value.ids.sorted().joinToString(",")
    is FieldValue.InIteration -> value.id
    is FieldValue.People -> value.people.map { it.login }.sorted().joinToString(",")
    is FieldValue.Milestone -> value.milestone.id
    is FieldValue.Parent -> value.issue.id
    is FieldValue.Labels -> value.labels.map { it.name.lowercase() }.sorted().joinToString(",")
    else -> textOf(value)
}

/** One entry of the list next to a sliced view. */
@Immutable
data class Slice(val key: String, val title: String, val count: Int, val value: FieldValue?)

/** Unlike in groups, an item with several labels or assignees counts for each of them. */
internal fun List<ProjectItem>.slicesBy(field: ProjectField): List<Slice> {
    val parts = flatMap { item -> item.valueOf(field)?.parts().orEmpty() }
    val counts = parts.groupingBy(field::keyOf).eachCount()
    val slices = parts.distinctBy(field::keyOf).sortedWith(field.valueOrder())
        .map { Slice(field.keyOf(it), field.textOf(it), counts.getValue(field.keyOf(it)), it) }
    val without = count { it.valueOf(field) == null }
    return if (without == 0) slices else slices + Slice(NO_VALUE, "No ${field.name}", without, null)
}

internal fun ProjectItem.isInSlice(field: ProjectField, key: String): Boolean {
    val value = valueOf(field) ?: return key == NO_VALUE
    return value.parts().any { field.keyOf(it) == key }
}

private fun FieldValue.parts(): List<FieldValue> = when (this) {
    is FieldValue.People -> people.map { FieldValue.People(listOf(it)) }
    is FieldValue.Labels -> labels.map { FieldValue.Labels(listOf(it)) }
    is FieldValue.Options -> ids.map { FieldValue.Options(it) }
    else -> listOf(this)
}

internal fun List<ProjectItem>.sumOf(field: ProjectField): Double = sumOf { (it.valueOf(field) as? FieldValue.Number)?.number ?: 0.0 }

/** Sorts by the first key, then by the second and so on. Items without a value come last in both directions. */
internal fun List<ProjectItem>.sortedBy(keys: List<SortKey>, fields: List<ProjectField>): List<ProjectItem> {
    val orders = keys.mapNotNull { key -> fields.byId(key.fieldId)?.let { it.itemOrder(key.descending) } }
    if (orders.isEmpty()) return this
    return sortedWith { a, b -> orders.firstNotNullOfOrNull { it.compare(a, b).takeIf { order -> order != 0 } } ?: 0 }
}

private fun ProjectField.itemOrder(descending: Boolean): Comparator<ProjectItem> {
    val order = valueOrder().let { if (descending) it.reversed() else it }
    return Comparator { a, b ->
        val first = a.valueOf(this)
        val second = b.valueOf(this)
        when {
            first == null || second == null -> (first == null).compareTo(second == null)
            else -> order.compare(first, second)
        }
    }
}

/** Options are ordered as the project lists them, everything else by size or alphabet. */
internal fun ProjectField.valueOrder(): Comparator<FieldValue> = Comparator { a, b ->
    when {
        a is FieldValue.Number && b is FieldValue.Number -> a.number.compareTo(b.number)
        a is FieldValue.Date && b is FieldValue.Date -> a.date.compareTo(b.date)
        a is FieldValue.Time && b is FieldValue.Time -> a.instant.compareTo(b.instant)
        a is FieldValue.Progress && b is FieldValue.Progress -> (a.completed * b.total).compareTo(b.completed * a.total)
        a is FieldValue.Options && b is FieldValue.Options -> positionOf(a).compareTo(positionOf(b))
        a is FieldValue.InIteration && b is FieldValue.InIteration -> compareValues(iteration(a.id)?.startDate, iteration(b.id)?.startDate)
        else -> textOf(a).compareTo(textOf(b), ignoreCase = true)
    }
}

private fun ProjectField.positionOf(value: FieldValue.Options): Int = options.indexOfFirst { it.id in value.ids }
