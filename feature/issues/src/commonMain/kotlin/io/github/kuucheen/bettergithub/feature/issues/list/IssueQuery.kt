package io.github.kuucheen.bettergithub.feature.issues.list

import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** The filters offered as buttons above a list of issues, with their name in GitHub's search syntax. */
enum class IssueFilter(val key: String, val title: String, val noneText: String?) {
    Author("author", "Author", null),
    Label("label", "Labels", "No labels"),
    Assignee("assignee", "Assignees", "No assignee"),
    Milestone("milestone", "Milestones", "No milestone"),
    Project("project", "Projects", "No projects"),
    Type("type", "Types", "No type"),
}

/** What a list can be sorted by. [key] is the value of `sort:` without its direction. */
enum class IssueSort(val key: String, val title: String) {
    Created("created", "Created on"),
    Updated("updated", "Last updated"),
    Comments("comments", "Total comments"),
    Reactions("reactions", "Total reactions"),
    ThumbsUp("reactions-+1", "👍 Thumbs up"),
    ThumbsDown("reactions--1", "👎 Thumbs down"),
    Rocket("reactions-rocket", "🚀 Rocket"),
    Hooray("reactions-tada", "🎉 Hooray"),
    Eyes("reactions-eyes", "👀 Eyes"),
    Heart("reactions-heart", "❤️ Heart"),
    Laugh("reactions-smile", "😄 Laugh"),
    Confused("reactions-thinking_face", "😕 Confused"),
}

/**
 * A search in GitHub's syntax, such as `is:issue state:open label:"good first issue"`.
 *
 * Filters read and replace single qualifiers. Everything they don't know stays exactly as the user typed it.
 */
data class IssueQuery(private val terms: List<String>) {
    /** True for open, false for closed, null when the query asks for both. */
    val isOpen: Boolean?
        get() {
            val states = terms.mapNotNull(::stateOf).toSet()
            return states.singleOrNull()
        }

    val sort: IssueSort get() = sortValue()?.let { value -> IssueSort.entries.firstOrNull { it.key == value.withoutDirection() } } ?: IssueSort.Created
    val descending: Boolean get() = sortValue()?.endsWith("-asc") != true

    /** The chosen values of [filter], without quotes. Excluded values such as `-label:bug` are not included. */
    fun values(filter: IssueFilter): Set<String> = values(filter.key)

    fun values(key: String): Set<String> = terms.filter { it.isQualifier(key) }.flatMap { it.substringAfter(':').splitValues() }.toSet()

    /** True when the query asks for issues without any value, as in `no:label`. */
    fun isNone(filter: IssueFilter): Boolean = terms.any { it.equals("no:${filter.key}", ignoreCase = true) }

    fun with(filter: IssueFilter, values: Collection<String>): IssueQuery =
        replace({ it.isQualifier(filter.key) || it.isNone(filter) }, values.map { "${filter.key}:${quote(it)}" })

    fun withNone(filter: IssueFilter): IssueQuery = replace({ it.isQualifier(filter.key) || it.isNone(filter) }, listOf("no:${filter.key}"))

    fun with(key: String, values: Collection<String>): IssueQuery = replace({ it.isQualifier(key) }, values.map { "$key:${quote(it)}" })

    fun withState(open: Boolean?): IssueQuery =
        replace({ stateOf(it) != null }, listOfNotNull(open?.let { if (it) "state:open" else "state:closed" }))

    fun sortedBy(sort: IssueSort, descending: Boolean): IssueQuery {
        val isDefault = sort == IssueSort.Created && descending
        return replace({ it.isQualifier("sort") }, if (isDefault) emptyList() else listOf("sort:${sort.key}-${if (descending) "desc" else "asc"}"))
    }

    /** What is sent to GitHub for the issues of [repo], or of all repositories when it is null. */
    fun toSearch(repo: RepoId?): String {
        val asksForIssues = terms.any { it.equals("is:issue", ignoreCase = true) || it.equals("type:issue", ignoreCase = true) }
        return (listOfNotNull(repo?.let { "repo:$it" }, "is:issue".takeIf { !asksForIssues }) + terms).joinToString(" ")
    }

    override fun toString(): String = terms.joinToString(" ")

    /** Puts [replacement] where the first term that [matches] was, so that the text doesn't jump around while filtering. */
    private fun replace(matches: (String) -> Boolean, replacement: List<String>): IssueQuery {
        val index = terms.indexOfFirst(matches).takeIf { it >= 0 } ?: terms.size
        return IssueQuery(terms.take(index) + replacement + terms.drop(index).filterNot(matches))
    }

    private fun sortValue(): String? = terms.lastOrNull { it.isQualifier("sort") }?.substringAfter(':')?.lowercase()

    companion object {
        fun parse(text: String): IssueQuery = IssueQuery(splitTerms(text))

        /** What github.com shows when an issue list is opened. */
        val Default = parse("is:issue state:open")
    }
}

private fun String.isQualifier(key: String): Boolean = startsWith("$key:", ignoreCase = true)

private fun String.isNone(filter: IssueFilter): Boolean = equals("no:${filter.key}", ignoreCase = true)

private fun String.withoutDirection(): String = removeSuffix("-desc").removeSuffix("-asc")

private fun stateOf(term: String): Boolean? = when (term.lowercase()) {
    "is:open", "state:open" -> true
    "is:closed", "state:closed" -> false
    else -> null
}

/** Quotes [value] when the search would otherwise split it. */
private fun quote(value: String): String =
    if (value.any { it.isWhitespace() || it in ",\"():" }) "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\"" else value

/** Splits at spaces, but not within quotes or parentheses. */
private fun splitTerms(text: String): List<String> = split(text) { char, depth -> char.isWhitespace() && depth == 0 }

/** Splits `bug,"help wanted"` into its values and removes the quotes. */
private fun String.splitValues(): List<String> = split(this) { char, _ -> char == ',' }.map { value ->
    if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) {
        value.substring(1, value.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
    } else {
        value
    }
}

private fun split(text: String, isSeparator: (char: Char, depth: Int) -> Boolean): List<String> {
    val parts = mutableListOf<String>()
    val part = StringBuilder()
    var quoted = false
    var escaped = false
    var depth = 0
    for (char in text) {
        if (!quoted && isSeparator(char, depth)) {
            if (part.isNotEmpty()) parts += part.toString()
            part.clear()
            continue
        }
        when {
            escaped -> escaped = false
            quoted && char == '\\' -> escaped = true
            char == '"' -> quoted = !quoted
            !quoted && char == '(' -> depth++
            !quoted && char == ')' && depth > 0 -> depth--
        }
        part.append(char)
    }
    if (part.isNotEmpty()) parts += part.toString()
    return parts
}
