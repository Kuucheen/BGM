package io.github.kuucheen.bettergithub.feature.projects.filter

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ofType
import io.github.kuucheen.bettergithub.feature.projects.model.textOf
import io.github.kuucheen.bettergithub.feature.projects.model.toFilterName
import io.github.kuucheen.bettergithub.feature.projects.model.toLocalDay
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus

/**
 * GitHub's filter for project items, applied to items that are already loaded.
 *
 * The syntax is described at
 * https://docs.github.com/issues/planning-and-tracking-with-projects/customizing-views-in-your-project/filtering-projects
 */
class ProjectFilter(filter: String, private val fields: List<ProjectField>, private val viewer: String?, private val today: LocalDate) {
    private val terms = parseFilter(filter)

    val isEmpty: Boolean get() = terms.isEmpty()

    /** Names in the filter that don't belong to any field. GitHub finds nothing for them. */
    val unknownNames: List<String> = terms.filterIsInstance<FilterTerm.Qualifier>().flatMap { term ->
        when (term.name) {
            in presenceNames -> term.operands.filterIsInstance<Operand.Exact>().map { it.value }.filter { fieldNamed(it) == null }
            in specialNames -> emptyList()
            else -> listOfNotNull(term.name.takeIf { fieldNamed(it) == null })
        }
    }

    fun matches(item: ProjectItem): Boolean = terms.all { term ->
        val matches = when (term) {
            is FilterTerm.Text -> item.contains(term.text)
            is FilterTerm.Qualifier -> term.operands.any { item.matches(term.name, it) }
        }
        matches != term.negated
    }

    /** Values a new item needs in order to show up under this filter, as far as the project can set them. */
    fun impliedValues(): Map<ProjectField, FieldValue> = buildMap {
        terms.filterIsInstance<FilterTerm.Qualifier>().filter { !it.negated }.forEach { term ->
            val field = fieldNamed(term.name)?.takeIf { it.isOwnedByProject } ?: return@forEach
            val value = (term.operands.singleOrNull() as? Operand.Exact)?.value ?: return@forEach
            impliedValue(field, value)?.let { put(field, it) }
        }
    }

    private fun impliedValue(field: ProjectField, value: String): FieldValue? = when (field.type) {
        FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT ->
            field.options.firstOrNull { it.name.equals(value, ignoreCase = true) }?.let { FieldValue.Options(it.id) }
        FieldType.ITERATION -> field.findIteration(value)?.let { FieldValue.InIteration(it.id) }
        FieldType.NUMBER -> value.toDoubleOrNull()?.let(FieldValue::Number)
        FieldType.DATE -> parseDate(value)?.let(FieldValue::Date)
        FieldType.TEXT -> value.takeUnless { '*' in it }?.let(FieldValue::Text)
        else -> null
    }

    private fun ProjectItem.matches(name: String, operand: Operand): Boolean {
        val value = (operand as? Operand.Exact)?.value.orEmpty()
        return when (name) {
            "is", "state" -> isKindOrState(value.lowercase())
            "no" -> fieldNamed(value)?.let { valueOf(it) == null } ?: false
            "has" -> fieldNamed(value)?.let { valueOf(it) != null } ?: false
            "reason" -> stateReason != null && stateReason.equals(value.replace('-', ' ').replace('_', ' '), ignoreCase = true)
            "last-updated" -> value.removeSuffix("s").removeSuffix("day").toIntOrNull()?.let { days ->
                updatedAt != null && updatedAt.toLocalDay().daysUntil(today) >= days
            } ?: false
            "updated" -> matchesDate(updatedAt?.toLocalDay(), operand)
            "created" -> matchesDate(createdAt?.toLocalDay(), operand)
            "closed" -> matchesDate(closedAt?.toLocalDay(), operand)
            else -> fieldNamed(name)?.let { field -> valueOf(field)?.let { matches(field, it, operand) } } ?: false
        }
    }

    /** As on github.com, drafts count as open issues. */
    private fun ProjectItem.isKindOrState(name: String): Boolean = when (name) {
        "issue" -> kind == ItemKind.Issue || kind == ItemKind.Draft
        "pr", "pull-request" -> kind == ItemKind.Pull
        "draft" -> state == SubjectState.IssueDraft || state == SubjectState.PullDraft
        "open" -> state in openStates
        "closed" -> state !in openStates
        "merged" -> state == SubjectState.PullMerged
        else -> false
    }

    private fun matches(field: ProjectField, value: FieldValue, operand: Operand): Boolean = when (value) {
        is FieldValue.Number -> matchesNumber(value.number, operand)
        is FieldValue.Date -> matchesDate(value.date, operand)
        is FieldValue.Time -> matchesDate(value.instant.toLocalDay(), operand)
        is FieldValue.InIteration -> field.iteration(value.id)?.let { matchesIteration(field, it, operand) } ?: false
        is FieldValue.Progress -> value.total > 0 && matchesNumber(value.completed * 100.0 / value.total, operand)
        else -> operand is Operand.Exact && candidates(field, value).any { matchesPattern(resolvePerson(operand.value), it) }
    }

    /** All spellings by which [value] can be found. */
    private fun candidates(field: ProjectField, value: FieldValue): List<String> = when (value) {
        is FieldValue.Options -> value.ids.mapNotNull { field.option(it)?.name }
        is FieldValue.People -> value.people.map { it.login }
        is FieldValue.Labels -> value.labels.map { it.name }
        is FieldValue.Repository -> listOf("${value.repo}", value.repo.name)
        is FieldValue.Pulls -> value.pulls.flatMap { listOf("${it.repo}#${it.number}", "#${it.number}", "${it.number}") }
        is FieldValue.Parent -> with(value.issue) { listOf("$repo#$number", "#$number", title) }
        else -> listOf(field.textOf(value))
    }

    private fun resolvePerson(value: String) = if (value.equals("@me", ignoreCase = true) && viewer != null) viewer else value

    private fun matchesNumber(number: Double, operand: Operand): Boolean =
        matchesOrdered(number, operand) { it.removeSuffix("%").toDoubleOrNull() }

    private fun matchesDate(date: LocalDate?, operand: Operand): Boolean = date != null && matchesOrdered(date, operand, ::parseDate)

    private fun matchesIteration(field: ProjectField, iteration: Iteration, operand: Operand): Boolean {
        if (operand is Operand.Exact && !operand.value.startsWith("@")) return matchesPattern(operand.value, iteration.title)
        return matchesOrdered(iteration.startDate, operand) { field.findIteration(it)?.startDate }
    }

    /** Compares [value] with an operand whose texts are understood by [parse]. What can't be understood matches nothing. */
    private fun <T : Comparable<T>> matchesOrdered(value: T, operand: Operand, parse: (String) -> T?): Boolean = when (operand) {
        is Operand.Exact -> operand.value == "*" || parse(operand.value)?.let { value.compareTo(it) == 0 } ?: false
        is Operand.Compared -> parse(operand.value)?.let { other ->
            when (operand.comparison) {
                Comparison.AtLeast -> value >= other
                Comparison.AtMost -> value <= other
                Comparison.More -> value > other
                Comparison.Less -> value < other
            }
        } ?: false
        is Operand.Range -> {
            val from = operand.from?.let(parse)
            val to = operand.to?.let(parse)
            val understood = (operand.from == null || from != null) && (operand.to == null || to != null)
            understood && (from == null || value >= from) && (to == null || value <= to)
        }
    }

    /** `2026-01-31`, `@today`, `@today-7d` or `@today+2w`. */
    private fun parseDate(text: String): LocalDate? {
        if (!text.startsWith("@today", ignoreCase = true)) return LocalDate.Formats.ISO.parseOrNull(text.take(10))
        val offset = text.drop("@today".length)
        if (offset.isEmpty()) return today
        val amount = offset.dropLast(1).toIntOrNull()?.takeIf { it in -MAX_OFFSET..MAX_OFFSET } ?: return null
        val unit = when (offset.last().lowercaseChar()) {
            'd' -> DateTimeUnit.DAY
            'w' -> DateTimeUnit.WEEK
            'm' -> DateTimeUnit.MONTH
            'q' -> DateTimeUnit.QUARTER
            'y' -> DateTimeUnit.YEAR
            else -> return null
        }
        return today.plus(amount, unit)
    }

    /** Finds an iteration by title or by `@current`, `@previous` and `@next`, with an optional offset such as `+2`. */
    private fun ProjectField.findIteration(text: String): Iteration? {
        val keyword = Regex("@(current|previous|next)([+-]\\d+)?", RegexOption.IGNORE_CASE).matchEntire(text)
            ?: return iterations.firstOrNull { it.title.equals(text, ignoreCase = true) }
        val next = iterations.indexOfFirst { it.startDate > today }.let { if (it < 0) iterations.size else it }
        val current = iterations.indexOfFirst { today in it }
        val base = when (keyword.groupValues[1].lowercase()) {
            "current" -> current.takeIf { it >= 0 } ?: return null
            "next" -> next
            else -> if (current >= 0) current - 1 else next - 1
        }
        return iterations.getOrNull(base + (keyword.groupValues[2].toIntOrNull() ?: 0))
    }

    /** Whether any word in one of the visible texts of this item starts with [text]. */
    private fun ProjectItem.contains(text: String): Boolean {
        if (title.hasWordStartingWith(text)) return true
        if (number != null && text.removePrefix("#") == "$number") return true
        if (repo != null && (repo.name.hasWordStartingWith(text) || "$repo".startsWith(text, ignoreCase = true))) return true
        return fields.any { field ->
            field.type in searchedTypes && valueOf(field)?.let { field.textOf(it).hasWordStartingWith(text) } ?: false
        }
    }

    private fun fieldNamed(name: String): ProjectField? {
        val key = name.toFilterName()
        return fields.firstOrNull { it.name.toFilterName() == key } ?: aliases[key]?.let(fields::ofType)
    }

    private companion object {
        /** Dates much further away don't exist, and calculating them fails. */
        const val MAX_OFFSET = 100_000

        val presenceNames = setOf("no", "has")
        val specialNames = setOf("is", "state", "reason", "last-updated", "updated", "created", "closed")
        val openStates = setOf(
            SubjectState.IssueOpen, SubjectState.IssueDraft, SubjectState.PullOpen, SubjectState.PullDraft, SubjectState.PullQueued,
        )
        val searchedTypes = setOf(
            FieldType.TEXT, FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT, FieldType.LABELS, FieldType.ASSIGNEES,
            FieldType.MILESTONE, FieldType.ITERATION, FieldType.ISSUE_TYPE,
        )
        val aliases = mapOf(
            "title" to FieldType.TITLE,
            "assignee" to FieldType.ASSIGNEES,
            "assignees" to FieldType.ASSIGNEES,
            "label" to FieldType.LABELS,
            "labels" to FieldType.LABELS,
            "milestone" to FieldType.MILESTONE,
            "repo" to FieldType.REPOSITORY,
            "repository" to FieldType.REPOSITORY,
            "reviewer" to FieldType.REVIEWERS,
            "reviewers" to FieldType.REVIEWERS,
            "type" to FieldType.ISSUE_TYPE,
            "parent-issue" to FieldType.PARENT_ISSUE,
            "linked-pull-requests" to FieldType.LINKED_PULL_REQUESTS,
            "sub-issues-progress" to FieldType.SUB_ISSUES_PROGRESS,
        )
    }
}

/** Compares the whole [text] with [pattern], in which `*` stands for anything. */
internal fun matchesPattern(pattern: String, text: String): Boolean {
    val parts = pattern.split('*')
    if (parts.size == 1) return pattern.equals(text, ignoreCase = true)
    if (!text.startsWith(parts.first(), ignoreCase = true)) return false
    var position = parts.first().length
    parts.subList(1, parts.lastIndex).forEach { part ->
        val index = text.indexOf(part, position, ignoreCase = true)
        if (index < 0) return false
        position = index + part.length
    }
    return text.length - position >= parts.last().length && text.endsWith(parts.last(), ignoreCase = true)
}

private fun String.hasWordStartingWith(prefix: String): Boolean {
    var index = indexOf(prefix, ignoreCase = true)
    while (index >= 0) {
        if (index == 0 || !this[index - 1].isLetterOrDigit()) return true
        index = indexOf(prefix, index + 1, ignoreCase = true)
    }
    return false
}
