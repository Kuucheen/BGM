package io.github.kuucheen.bettergithub.feature.search.query

import io.github.kuucheen.bettergithub.core.navigation.SearchType
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** What can be entered for a filter besides choosing one of its options. */
enum class FilterInput(val placeholder: String) {
    None(""),
    Text("Enter a value"),
    Number("Number or range: 100, >100, 10..50"),
    Date("Date or range: 2026-01-31, >2026-01-31"),
    Language("Find a language"),
    Person("Find a person"),
    Owner("Find a person or organization"),
    Repository("Find a repository"),
}

/** One choice of a [SearchFilter], which stands for one or more qualifiers. */
class FilterOption(val title: String, qualifiers: String) {
    val qualifiers: List<SearchPart.Qualifier> = SearchQuery.parse(qualifiers).qualifiers
}

/** A part of the search that can be changed without knowing the syntax. [name] is the qualifier that [input] is stored in. */
class SearchFilter(val title: String, val name: String? = null, val input: FilterInput = FilterInput.None, val options: List<FilterOption> = emptyList()) {
    private val optionQualifiers = options.flatMap { it.qualifiers }.toSet()

    /** `is:`, `in:` and `no:` are shared by several filters, which must not remove each other's values. */
    private fun owns(qualifier: SearchPart.Qualifier): Boolean =
        !qualifier.excluded && if (qualifier.name in sharedNames) qualifier in optionQualifiers else qualifier.name == name || optionQualifiers.any { it.name == qualifier.name }

    fun selectedOption(query: SearchQuery): FilterOption? =
        options.filter { query.qualifiers.containsAll(it.qualifiers) }.maxByOrNull { it.qualifiers.size }

    /** What is chosen in [query] in words, or null when this filter isn't used. */
    fun describe(query: SearchQuery): String? = selectedOption(query)?.title ?: query.qualifiers.filter(::owns).ifEmpty { null }?.joinToString { it.value }

    fun select(query: SearchQuery, option: FilterOption): SearchQuery = query.replace(option.qualifiers, ::owns)

    fun select(query: SearchQuery, value: String): SearchQuery = query.replace(listOf(SearchPart.Qualifier(name!!, value.trim())), ::owns)

    fun clear(query: SearchQuery): SearchQuery = query.replace(emptyList(), ::owns)

    private companion object {
        val sharedNames = setOf("is", "in", "no")
    }
}

/** The filters github.com offers for [type], most useful first. */
fun filtersFor(type: SearchType, today: LocalDate): List<SearchFilter> = when (type) {
    SearchType.Repositories -> repositoryFilters(today)
    SearchType.Code -> codeFilters
    SearchType.Issues -> issueFilters(today)
    SearchType.PullRequests -> pullRequestFilters(today)
    SearchType.Discussions -> discussionFilters(today)
    SearchType.Users -> peopleFilters(today) + SearchFilter("Sponsorable", options = listOf(FilterOption("Can be sponsored", "is:sponsorable")))
    SearchType.Organizations -> peopleFilters(today)
    SearchType.Commits -> commitFilters(today)
    SearchType.Topics -> topicFilters(today)
}

internal fun sortFilter(vararg options: Pair<String, String>) = SearchFilter("Sort", "sort", options = options.map { (title, value) -> FilterOption(title, "sort:$value") })

internal val languageFilter = SearchFilter("Language", "language", FilterInput.Language)

internal val repositorySort = sortFilter(
    "Most stars" to "stars-desc", "Fewest stars" to "stars-asc", "Most forks" to "forks-desc", "Fewest forks" to "forks-asc",
    "Recently updated" to "updated-desc", "Least recently updated" to "updated-asc", "Most help wanted issues" to "help-wanted-issues-desc",
)

private val ownerFilter = SearchFilter("Owner", "user", FilterInput.Owner, listOf(FilterOption("Me", "user:@me")))
private val repositoryFilter = SearchFilter("Repository", "repo", FilterInput.Repository)
private val archivedFilter = SearchFilter(
    "Archived", "archived", options = listOf(FilterOption("Not archived", "archived:false"), FilterOption("Only archived", "archived:true")),
)

internal fun dateFilter(title: String, name: String, today: LocalDate): SearchFilter {
    fun since(period: DatePeriod) = "$name:>=${today.minus(period)}"
    return SearchFilter(
        title, name, FilterInput.Date,
        listOf(
            FilterOption("Past day", since(DatePeriod(days = 1))),
            FilterOption("Past week", since(DatePeriod(days = 7))),
            FilterOption("Past month", since(DatePeriod(months = 1))),
            FilterOption("Past year", since(DatePeriod(years = 1))),
        ),
    )
}

private fun numberFilter(title: String, name: String, vararg above: Int) =
    SearchFilter(title, name, FilterInput.Number, above.map { FilterOption("More than $it", "$name:>$it") })

private fun personFilter(title: String, name: String) = SearchFilter(title, name, FilterInput.Person, listOf(FilterOption("Me", "$name:@me")))

private fun repositoryFilters(today: LocalDate) = listOf(
    repositorySort,
    languageFilter,
    numberFilter("Stars", "stars", 10, 100, 1000, 10_000),
    dateFilter("Last push", "pushed", today),
    ownerFilter,
    SearchFilter("Topic", "topic", FilterInput.Text),
    dateFilter("Created", "created", today),
    numberFilter("Forks", "forks", 10, 100, 1000),
    SearchFilter(
        "License", "license", FilterInput.Text,
        listOf(
            FilterOption("MIT", "license:mit"), FilterOption("Apache 2.0", "license:apache-2.0"), FilterOption("GPL family", "license:gpl"),
            FilterOption("BSD 3-Clause", "license:bsd-3-clause"), FilterOption("MPL 2.0", "license:mpl-2.0"), FilterOption("The Unlicense", "license:unlicense"),
        ),
    ),
    SearchFilter("Visibility", options = listOf(FilterOption("Public", "is:public"), FilterOption("Private", "is:private"))),
    archivedFilter,
    SearchFilter("Include forks", "fork", options = listOf(FilterOption("Include forks", "fork:true"), FilterOption("Only forks", "fork:only"))),
    SearchFilter(
        "Contribute",
        options = listOf(
            FilterOption("Has good first issues", "good-first-issues:>0"), FilterOption("Has help wanted issues", "help-wanted-issues:>0"),
        ),
    ),
    SearchFilter(
        "Search in",
        options = listOf(
            FilterOption("Name", "in:name"), FilterOption("Description", "in:description"),
            FilterOption("Topics", "in:topics"), FilterOption("README", "in:readme"),
        ),
    ),
)

private val codeFilters = listOf(
    languageFilter,
    repositoryFilter,
    ownerFilter,
    SearchFilter("Path", "path", FilterInput.Text),
    SearchFilter("File name", "filename", FilterInput.Text),
    SearchFilter("Extension", "extension", FilterInput.Text),
    SearchFilter("Search in", options = listOf(FilterOption("File contents", "in:file"), FilterOption("File path", "in:path"))),
)

private val conversationSort = sortFilter(
    "Newest" to "created-desc", "Oldest" to "created-asc", "Most commented" to "comments-desc", "Least commented" to "comments-asc",
    "Recently updated" to "updated-desc", "Least recently updated" to "updated-asc", "Most reactions" to "reactions-desc",
)

private val labelFilter = SearchFilter(
    "Label", "label", FilterInput.Text,
    listOf("bug", "documentation", "enhancement", "good first issue", "help wanted", "question").map { FilterOption(it, "label:\"$it\"") },
)

private val missingFilter = SearchFilter(
    "Without",
    options = listOf(
        FilterOption("No assignee", "no:assignee"), FilterOption("No label", "no:label"),
        FilterOption("No milestone", "no:milestone"), FilterOption("No project", "no:project"),
    ),
)

private fun conversationFilters(today: LocalDate) = listOf(
    personFilter("Mentions", "mentions"),
    personFilter("Commenter", "commenter"),
    personFilter("Involves", "involves"),
    numberFilter("Comments", "comments", 5, 20, 100),
    dateFilter("Created", "created", today),
    dateFilter("Updated", "updated", today),
    SearchFilter("Milestone", "milestone", FilterInput.Text),
    missingFilter,
    languageFilter,
    archivedFilter,
)

private fun issueFilters(today: LocalDate) = listOf(
    SearchFilter(
        "State",
        options = listOf(
            FilterOption("Open", "is:open"), FilterOption("Closed", "is:closed"), FilterOption("Completed", "is:closed reason:completed"),
            FilterOption("Not planned", "is:closed reason:\"not planned\""), FilterOption("Duplicate", "is:closed reason:duplicate"),
        ),
    ),
    conversationSort,
    repositoryFilter,
    personFilter("Author", "author"),
    personFilter("Assignee", "assignee"),
    labelFilter,
    ownerFilter,
    SearchFilter("Type", "type", FilterInput.Text, listOf("Bug", "Feature", "Task").map { FilterOption(it, "type:$it") }),
    SearchFilter("Pull request", options = listOf(FilterOption("Has a linked pull request", "linked:pr"))),
) + conversationFilters(today)

private fun pullRequestFilters(today: LocalDate) = listOf(
    SearchFilter(
        "State",
        options = listOf(
            FilterOption("Open", "is:open"), FilterOption("Draft", "is:open is:draft"), FilterOption("Merged", "is:merged"),
            FilterOption("Closed", "is:closed"), FilterOption("Closed without merging", "is:closed is:unmerged"),
        ),
    ),
    conversationSort,
    repositoryFilter,
    personFilter("Author", "author"),
    SearchFilter(
        "Reviews", "review",
        options = listOf(
            FilterOption("No reviews", "review:none"), FilterOption("Review required", "review:required"),
            FilterOption("Approved", "review:approved"), FilterOption("Changes requested", "review:changes_requested"),
        ),
    ),
    SearchFilter(
        "Checks", "status",
        options = listOf(FilterOption("Successful", "status:success"), FilterOption("Failing", "status:failure"), FilterOption("Pending", "status:pending")),
    ),
    personFilter("Review requested from", "review-requested"),
    personFilter("Reviewed by", "reviewed-by"),
    personFilter("Assignee", "assignee"),
    labelFilter,
    ownerFilter,
    SearchFilter("Base branch", "base", FilterInput.Text),
    SearchFilter("Head branch", "head", FilterInput.Text),
    dateFilter("Merged", "merged", today),
) + conversationFilters(today)

private fun discussionFilters(today: LocalDate) = listOf(
    SearchFilter("Answer", options = listOf(FilterOption("Answered", "is:answered"), FilterOption("Unanswered", "is:unanswered"))),
    SearchFilter("State", options = listOf(FilterOption("Open", "is:open"), FilterOption("Closed", "is:closed"))),
    sortFilter("Newest" to "created-desc", "Recently updated" to "updated-desc", "Most commented" to "comments-desc", "Most interactions" to "interactions-desc"),
    repositoryFilter,
    personFilter("Author", "author"),
    SearchFilter("Category", "category", FilterInput.Text),
    ownerFilter,
    personFilter("Commenter", "commenter"),
    dateFilter("Created", "created", today),
    dateFilter("Updated", "updated", today),
)

private fun peopleFilters(today: LocalDate) = listOf(
    sortFilter("Most followers" to "followers-desc", "Most repositories" to "repositories-desc", "Recently joined" to "joined-desc", "First to join" to "joined-asc"),
    SearchFilter("Location", "location", FilterInput.Text),
    languageFilter,
    numberFilter("Followers", "followers", 10, 100, 1000),
    numberFilter("Repositories", "repos", 10, 50, 100),
    dateFilter("Joined", "created", today),
    SearchFilter("Search in", options = listOf(FilterOption("Username", "in:login"), FilterOption("Name", "in:name"), FilterOption("Email", "in:email"))),
)

private fun commitFilters(today: LocalDate) = listOf(
    sortFilter(
        "Recently authored" to "author-date-desc", "Least recently authored" to "author-date-asc",
        "Recently committed" to "committer-date-desc", "Least recently committed" to "committer-date-asc",
    ),
    repositoryFilter,
    personFilter("Author", "author"),
    personFilter("Committer", "committer"),
    ownerFilter,
    dateFilter("Authored", "author-date", today),
    dateFilter("Committed", "committer-date", today),
    SearchFilter("Merge commits", "merge", options = listOf(FilterOption("Only merge commits", "merge:true"), FilterOption("Without merge commits", "merge:false"))),
)

private fun topicFilters(today: LocalDate) = listOf(
    SearchFilter("Kind", options = listOf(FilterOption("Featured", "is:featured"), FilterOption("Curated", "is:curated"))),
    numberFilter("Repositories", "repositories", 100, 1000, 10_000),
    dateFilter("Created", "created", today),
)

internal val languageTypes = setOf(SearchType.Repositories, SearchType.Code, SearchType.Issues, SearchType.PullRequests, SearchType.Users, SearchType.Organizations)

/** The languages people search for most. Others can be typed. */
internal val languages = listOf(
    "Assembly", "Astro", "Batchfile", "C", "C#", "C++", "Clojure", "CMake", "COBOL", "CoffeeScript", "Common Lisp", "Crystal", "CSS", "Cuda", "D",
    "Dart", "Dockerfile", "Elixir", "Elm", "Emacs Lisp", "Erlang", "F#", "Fortran", "GDScript", "Gleam", "GLSL", "Go", "Groovy", "Haskell", "HCL",
    "HTML", "Java", "JavaScript", "Jinja", "Julia", "Jupyter Notebook", "Just", "Kotlin", "Lean", "Lua", "Makefile", "Markdown", "MATLAB", "MDX",
    "Mojo", "Nim", "Nix", "Objective-C", "OCaml", "Odin", "Pascal", "Perl", "PHP", "PowerShell", "Prolog", "Python", "R", "Racket", "Roff", "Ruby",
    "Rust", "Scala", "Scheme", "SCSS", "Shell", "Solidity", "Starlark", "Svelte", "Swift", "SystemVerilog", "Tcl", "TeX", "TypeScript", "Typst",
    "V", "Verilog", "VHDL", "Vim Script", "Visual Basic .NET", "Vue", "WebAssembly", "Zig",
)
