package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.feature.pulls.list.SearchQuery
import io.github.kuucheen.bettergithub.feature.pulls.list.forSearch
import io.github.kuucheen.bettergithub.feature.pulls.list.isOpen
import io.github.kuucheen.bettergithub.feature.pulls.list.reviewOptions
import io.github.kuucheen.bettergithub.feature.pulls.list.select
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import io.github.kuucheen.bettergithub.feature.pulls.list.withOpen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchQueryTest {
    @Test
    fun keepsQuotedValuesTogether() {
        val query = SearchQuery.parse("""is:open  label:"help wanted" "exact words" crash""")

        assertEquals(listOf("is:open", """label:"help wanted"""", "\"exact words\"", "crash"), query.terms)
        assertEquals(listOf("help wanted"), query.values("label"))
        assertTrue(query.hasText)
    }

    @Test
    fun survivesAnUnfinishedQuote() {
        assertEquals(listOf("is:open", "label:\"help wan"), SearchQuery.parse("is:open label:\"help wan").terms)
    }

    @Test
    fun replacesAndQuotesFilterValues() {
        val query = SearchQuery.parse("is:open label:bug crash").with("label", listOf("good first issue", "p1"))

        assertEquals("""is:open crash label:"good first issue" label:p1""", query.toString())
        assertEquals("is:open crash", query.with("label", null).toString())
    }

    @Test
    fun switchesBetweenOpenAndClosed() {
        val merged = SearchQuery.parse("author:@me is:merged")

        assertEquals(false, merged.isOpen)
        assertEquals("is:open author:@me", merged.withOpen(true).toString())
        assertEquals("is:closed author:@me", merged.withOpen(true).withOpen(false).toString())
        assertNull(SearchQuery.parse("author:@me").isOpen)
    }

    @Test
    fun reviewFilterIsExclusive() {
        val query = SearchQuery.parse("is:open review:none")
        val approved = reviewOptions.first { it.title == "Approved review" }

        val changed = query.select(reviewOptions, approved)

        assertEquals("is:open review:approved", changed.toString())
        assertEquals(approved, changed.selected(reviewOptions))
        assertEquals("is:open", changed.select(reviewOptions, null).toString())
    }

    @Test
    fun negatedTermsAreNotMistakenForThePlainOnes() {
        val query = SearchQuery.parse("-reviewed-by:@me")

        assertEquals("Not reviewed by you", query.selected(reviewOptions)?.title)
        assertNull(query.value("reviewed-by"))
    }

    @Test
    fun searchIsLimitedToPullRequestsAndSorted() {
        assertEquals("repo:cli/cli is:pr is:open sort:created-desc", SearchQuery.parse("is:open").forSearch("repo:cli/cli"))
        assertEquals("is:pr is:open crash", SearchQuery.parse("is:pr is:open crash").forSearch())
        assertEquals("is:pr sort:updated-asc", SearchQuery.parse("sort:updated-asc").forSearch())
    }
}
