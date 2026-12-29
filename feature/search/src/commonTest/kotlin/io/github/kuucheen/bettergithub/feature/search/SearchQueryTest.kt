package io.github.kuucheen.bettergithub.feature.search

import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchPart
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.complete
import io.github.kuucheen.bettergithub.feature.search.query.completionsOf
import io.github.kuucheen.bettergithub.feature.search.query.filtersFor
import io.github.kuucheen.bettergithub.feature.search.query.problemsOf
import io.github.kuucheen.bettergithub.feature.search.query.textFor
import io.github.kuucheen.bettergithub.feature.search.query.typeOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class SearchQueryTest {
    private val today = LocalDate(2026, 3, 1)
    private fun parse(text: String) = SearchQuery.parse(text)
    private fun filter(type: SearchType, title: String) = filtersFor(type, today).first { it.title == title }

    @Test
    fun splitsTextAndQualifiers() {
        val query = parse("""  "exact phrase" crash Label:"good first issue" -author:ann https://a.b foo:bar language: """)
        assertEquals("\"exact phrase\" crash https://a.b foo:bar language:", query.text)
        assertEquals(listOf(SearchPart.Qualifier("label", "good first issue"), SearchPart.Qualifier("author", "ann", excluded = true)), query.qualifiers)
        assertEquals("""a label:"good first issue" -author:ann""", parse("""a   label:"good first issue" -author:ann""").toString())
        assertEquals("""label:"bug","help wanted" x""", parse("""label:"bug","help wanted" x""").toString())
        assertEquals("""a "b c""", parse("""a "b c""").toString())
    }

    @Test
    fun filtersReplaceOnlyTheirOwnQualifiers() {
        val state = filter(SearchType.PullRequests, "State")
        val query = parse("is:locked is:open crash is:draft author:ann")
        assertEquals("Draft", state.describe(query))
        assertEquals("is:locked is:merged crash author:ann", state.select(query, state.options.first { it.title == "Merged" }).toString())
        assertEquals("is:locked crash author:ann", state.clear(query).toString())

        val stars = filter(SearchType.Repositories, "Stars")
        assertEquals("More than 100", stars.describe(parse("stars:>100")))
        assertEquals("10..50", stars.describe(parse("stars:10..50")))
        assertEquals(null, stars.describe(parse("kotlin")))
        assertEquals("kotlin stars:>5", stars.select(parse("kotlin stars:1 stars:2"), " >5 ").toString())
        assertEquals("""label:"help wanted"""", filter(SearchType.Issues, "Label").select(parse("label:bug"), "help wanted").toString())
    }

    @Test
    fun datesAreCountedFromToday() {
        val created = filter(SearchType.Repositories, "Created")
        assertEquals("created:>=2026-02-01", created.select(SearchQuery(), created.options.first { it.title == "Past month" }).toString())
    }

    @Test
    fun recognizesTheTypeAndAsksForItOnce() {
        assertEquals(SearchType.PullRequests, typeOf(parse("is:open is:pr")))
        assertEquals(SearchType.Issues, typeOf(parse("label:bug crash")))
        assertEquals(null, typeOf(parse("kotlin language:kotlin")))
        assertEquals("is:open crash is:issue", parse("is:open is:pr crash").textFor(SearchType.Issues))
        assertEquals("is:pr crash", parse("is:pr crash").textFor(SearchType.Repositories))
        assertEquals("type:Bug x is:issue", parse("type:Bug x").textFor(SearchType.Issues))
    }

    @Test
    fun explainsWhatGitHubSilentlyIgnores() {
        assertEquals(emptyList(), problemsOf(parse("stars:>=100 forks:10..* created:2026-01..2026-02-03 pushed:>@today-7d (a OR b) repo:cli/cli")))
        assertEquals(5, problemsOf(parse("stars:many created:yesterday repo:cli (a \"b")).size)
    }

    @Test
    fun completesTheLastWord() {
        val filters = filtersFor(SearchType.Repositories, today)
        assertEquals(listOf("language:"), completionsOf("compose lang", null, filters))
        assertTrue("language:Kotlin" in completionsOf("compose language:ko", null, filters))
        assertEquals("compose language:Kotlin ", complete("compose language:ko", "language:Kotlin"))
        assertEquals("compose -language:", complete("compose -lan", "language:"))
        assertEquals(emptyList(), completionsOf("compose ", null, filters))
    }

    @Test
    fun repositorySearchOnlySuggestsNumberedSubjects() {
        assertEquals("cli/cli#123", suggestionText(parse("repo:cli/cli #123")))
        assertEquals("", suggestionText(parse("repo:cli/cli crash")))
        assertEquals("cli/cli#123", suggestionText(parse("cli/cli#123")))
        assertEquals("cli", suggestionText(parse("cli language:Go")))
    }

    @Test
    fun savedSearchesKeepTheirType() {
        val search = SavedSearch("a|b is:open", SearchType.Issues)
        assertEquals(search, SavedSearch.parse(search.serialize()))
        assertEquals(SavedSearch("a", null), SavedSearch.parse(SavedSearch("a", null).serialize()))
    }
}
