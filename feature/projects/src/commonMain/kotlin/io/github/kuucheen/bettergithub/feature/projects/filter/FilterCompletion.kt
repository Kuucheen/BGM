package io.github.kuucheen.bettergithub.feature.projects.filter

import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.textOf

/** Something that can follow what the user typed so far. [filter] is the whole filter after choosing it. */
data class FilterCompletion(val text: String, val filter: String)

private const val MAX_COMPLETIONS = 12
private val generalNames = listOf("is", "no", "has", "reason", "updated", "last-updated")
private val states = listOf("open", "closed", "merged", "draft", "issue", "pr")
private val reasons = listOf("completed", "not planned", "reopened")
private val dates = listOf("@today", ">@today-7d", "<@today")

/** Completes the last word of [filter]: names of fields first, then the values of the chosen field. */
fun completeFilter(filter: String, fields: List<ProjectField>, items: List<ProjectItem>): List<FilterCompletion> {
    val word = filter.substring(lastWordStart(filter))
    val sign = if (word.startsWith("-")) "-" else ""
    val typed = word.removePrefix("-")
    val before = filter.dropLast(word.length)
    if (':' !in typed) {
        val names = fields.filter { it.type != FieldType.TITLE }.map { it.filterName } + generalNames
        return names.distinct().filter { it.startsWith(typed, ignoreCase = true) }.take(MAX_COMPLETIONS)
            .map { FilterCompletion("$sign$it:", "$before$sign$it:") }
    }
    val name = typed.substringBefore(':')
    val chosen = typed.substringAfter(':').substringBeforeLast(',', "")
    val value = typed.substringAfter(':').substringAfterLast(',').trim('"')
    val prefix = before + sign + name + ":" + if (chosen.isEmpty()) "" else "$chosen,"
    return valuesOf(
        name.lowercase(), fields, items,
    ).filter { it.contains(value, ignoreCase = true) && !it.equals(value, ignoreCase = true) }
        .distinct().take(MAX_COMPLETIONS)
        .map { FilterCompletion(it, "$prefix${if (it.startsWith('>') || it.startsWith('<')) it else quoteForFilter(it)} ") }
}

private fun lastWordStart(filter: String): Int {
    var isQuoted = false
    var start = 0
    filter.forEachIndexed { index, char ->
        if (char == '"') isQuoted = !isQuoted
        if (char.isWhitespace() && !isQuoted) start = index + 1
    }
    return start
}

private fun valuesOf(name: String, fields: List<ProjectField>, items: List<ProjectItem>): List<String> {
    when (name) {
        "is", "state" -> return states
        "reason" -> return reasons
        "no", "has" -> return fields.filter { it.type != FieldType.TITLE }.map { it.filterName }
        "updated", "created", "closed" -> return dates
        "last-updated" -> return listOf("7days", "14days", "30days")
    }
    val field = fields.firstOrNull { it.filterName == name } ?: return emptyList()
    val used by lazy { items.mapNotNull { it.valueOf(field) } }
    return when (field.type) {
        FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT -> field.options.map { it.name }
        FieldType.ITERATION -> listOf("@current", "@next", "@previous") + field.iterations.map { it.title }.reversed()
        FieldType.DATE -> dates
        FieldType.ASSIGNEES, FieldType.REVIEWERS ->
            listOf("@me") + used.filterIsInstance<FieldValue.People>().flatMap { value -> value.people.map { it.login } }.byFrequency()
        FieldType.LABELS -> used.filterIsInstance<FieldValue.Labels>().flatMap { value -> value.labels.map { it.name } }.byFrequency()
        FieldType.PARENT_ISSUE -> used.filterIsInstance<FieldValue.Parent>().map { "${it.issue.repo}#${it.issue.number}" }.byFrequency()
        else -> used.map(field::textOf).byFrequency()
    }
}

private fun List<String>.byFrequency(): List<String> = groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }
