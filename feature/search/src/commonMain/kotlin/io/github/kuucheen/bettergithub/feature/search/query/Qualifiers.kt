package io.github.kuucheen.bettergithub.feature.search.query

import io.github.kuucheen.bettergithub.core.navigation.SearchType

/** Everything GitHub understands in front of a colon. Other words with a colon are searched for like any text. */
internal val knownQualifiers = setOf(
    "archived", "assignee", "author", "author-date", "author-email", "author-name", "base", "category", "closed", "commenter", "comments",
    "committer", "committer-date", "committer-email", "committer-name", "created", "draft", "extension", "filename", "followers", "fork",
    "forks", "fullname", "good-first-issues", "has", "hash", "head", "help-wanted-issues", "in", "interactions", "involves", "is", "label",
    "language", "license", "linked", "location", "mentions", "merge", "merged", "milestone", "mirror", "no", "org", "parent", "path",
    "project", "pushed", "reactions", "reason", "repo", "repos", "repositories", "review", "review-requested", "reviewed-by", "sha", "size",
    "sort", "stars", "state", "status", "sub-issue", "team", "team-review-requested", "template", "topic", "topics", "tree", "type",
    "updated", "user", "user-review-requested",
)

private val numberQualifiers = setOf(
    "comments", "followers", "forks", "good-first-issues", "help-wanted-issues", "interactions", "reactions", "repos", "repositories", "size",
    "stars", "topics",
)

private val dateQualifiers = setOf("author-date", "closed", "committer-date", "created", "merged", "pushed", "updated")

private const val NUMBER = """\d+"""
private const val DATE = """(\d{4}(-\d{2}(-\d{2}(T[\d:]+(Z|[+-]\d{2}:\d{2})?)?)?)?|@today(-\d+[dwmy])?)"""
private val numberRange = rangeOf(NUMBER)
private val dateRange = rangeOf(DATE)

private fun rangeOf(value: String) = Regex("""(>=|<=|>|<)?$value|($value|\*)\.\.($value|\*)""")

/**
 * What GitHub won't understand in [query]. It answers such searches with zero results instead of an error,
 * so the app has to explain them itself.
 */
fun problemsOf(query: SearchQuery): List<String> = buildList {
    if (query.toString().count { it == '"' } % 2 == 1) add("A quotation mark is missing.")
    val text = query.text
    if (text.count { it == '(' } != text.count { it == ')' }) add("A parenthesis is missing.")
    query.qualifiers.forEach {
        when {
            it.name in numberQualifiers && !numberRange.matches(it.value) -> add("“$it” needs a number, such as 100, >100 or 10..50.")
            it.name in dateQualifiers && !dateRange.matches(it.value) -> add("“$it” needs a date, such as 2026-01-31 or >2026-01-31.")
            it.name == "repo" && it.value.count { char -> char == '/' } != 1 -> add("“$it” needs the owner too, such as repo:cli/cli.")
        }
    }
}

/** Which kind of results [query] is about, going by its qualifiers. */
fun typeOf(query: SearchQuery): SearchType? {
    val kinds = query.qualifiers.filter { !it.excluded && (it.name == "is" || it.name == "type") }.map { it.value.lowercase() }
    val names = query.qualifiers.map { it.name }.toSet()
    return when {
        "pr" in kinds || "pull-request" in kinds || "merged" in kinds || "draft" in kinds -> SearchType.PullRequests
        "issue" in kinds -> SearchType.Issues
        "discussion" in kinds || "answered" in kinds || "unanswered" in kinds -> SearchType.Discussions
        "org" in kinds -> SearchType.Organizations
        "user" in kinds -> SearchType.Users
        names.any { it in setOf("review", "review-requested", "reviewed-by", "merged", "head", "base") } -> SearchType.PullRequests
        "open" in kinds || "closed" in kinds || names.any { it in setOf("assignee", "label", "mentions", "milestone", "involves") } -> SearchType.Issues
        names.any { it in setOf("path", "filename", "extension") } -> SearchType.Code
        names.any { it in setOf("committer", "author-date", "committer-date", "merge") } -> SearchType.Commits
        else -> null
    }
}

/** The text to send for results of [type]. Issues and pull requests share one index, and so do people and organizations. */
fun SearchQuery.textFor(type: SearchType): String {
    val kind = when (type) {
        SearchType.Issues -> "is:issue"
        SearchType.PullRequests -> "is:pr"
        SearchType.Users -> "type:user"
        SearchType.Organizations -> "type:org"
        SearchType.Discussions -> ""
        else -> return toString()
    }
    val names = setOf("issue", "pr", "pull-request", "discussion", "user", "org")
    val rest = replace(emptyList()) { (it.name == "is" || it.name == "type") && it.value.lowercase() in names }
    return "$rest $kind".trim()
}

/** Ways to finish the last word of [input], for example `language:kotlin` for `language:ko`. */
fun completionsOf(input: String, type: SearchType?, filters: List<SearchFilter>): List<String> {
    val word = input.takeLastWhile { !it.isWhitespace() }.removePrefix("-").lowercase()
    if (word.length < 2) return emptyList()
    val options = filters.flatMap { it.options }.filter { it.qualifiers.size == 1 }.map { it.qualifiers.single().toString() }
    val names = filters.mapNotNull { it.name }.distinct().map { "$it:" }
    val candidates = if (':' in word) options + if (type == null || type in languageTypes) languages.map { "language:${it.quoted()}" } else emptyList() else names
    return candidates.distinct().filter { it.lowercase().startsWith(word) && it.lowercase() != word }.take(MAX_COMPLETIONS)
}

/** Puts [completion] in the place of the last word. */
fun complete(input: String, completion: String): String {
    val word = input.takeLastWhile { !it.isWhitespace() }
    val minus = if (word.startsWith('-')) "-" else ""
    return input.removeSuffix(word) + minus + completion + if (completion.endsWith(':')) "" else " "
}

private const val MAX_COMPLETIONS = 5

private fun String.quoted() = if (' ' in this) "\"$this\"" else this
