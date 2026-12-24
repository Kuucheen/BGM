package io.github.kuucheen.bettergithub.feature.issues.list

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IssueQueryTest {
    @Test
    fun keepsWhatTheUserTyped() {
        val text = """is:issue crash on "start up" (label:bug OR label:"needs triage") -author:app/bot"""
        assertEquals(text, IssueQuery.parse("  $text ").toString())
    }

    @Test
    fun readsValuesWithQuotesAndCommas() {
        val query = IssueQuery.parse("""label:bug,"help wanted" Label:"say \"hi\"" -label:wip""")
        assertEquals(setOf("bug", "help wanted", "say \"hi\""), query.values(IssueFilter.Label))
    }

    @Test
    fun replacesFiltersInPlace() {
        val query = IssueQuery.parse("is:issue author:monalisa crash label:bug")
        assertEquals("is:issue author:hubot crash label:bug", query.with(IssueFilter.Author, listOf("hubot")).toString())
        assertEquals("is:issue crash label:bug", query.with(IssueFilter.Author, emptyList()).toString())
        assertEquals(
            """is:issue author:monalisa crash label:bug label:"good first issue"""",
            query.with(IssueFilter.Label, listOf("bug", "good first issue")).toString(),
        )
    }

    @Test
    fun quotesOnlyWhenNeeded() {
        val query = IssueQuery.parse("")
        assertEquals("label:area/ui", query.with(IssueFilter.Label, listOf("area/ui")).toString())
        assertEquals("""label:"a,b" label:"type: bug"""", query.with(IssueFilter.Label, listOf("a,b", "type: bug")).toString())
        assertEquals(setOf("a,b", "type: bug"), IssueQuery.parse("""label:"a,b" label:"type: bug"""").values(IssueFilter.Label))
    }

    @Test
    fun noneReplacesValuesAndTheOtherWayRound() {
        val none = IssueQuery.parse("is:issue milestone:v1").withNone(IssueFilter.Milestone)
        assertEquals("is:issue no:milestone", none.toString())
        assertTrue(none.isNone(IssueFilter.Milestone))
        assertEquals("is:issue milestone:v2", none.with(IssueFilter.Milestone, listOf("v2")).toString())
    }

    @Test
    fun understandsBothWaysToWriteStates() {
        assertEquals(true, IssueQuery.parse("is:open is:issue").isOpen)
        assertEquals(false, IssueQuery.parse("state:closed").isOpen)
        assertNull(IssueQuery.parse("is:issue").isOpen)
        assertEquals("state:closed is:issue", IssueQuery.parse("is:open is:issue").withState(false).toString())
        assertEquals("is:issue", IssueQuery.Default.withState(null).toString())
    }

    @Test
    fun readsAndWritesSorting() {
        assertEquals(IssueSort.Created, IssueQuery.Default.sort)
        assertTrue(IssueQuery.Default.descending)
        val oldest = IssueQuery.Default.sortedBy(IssueSort.Updated, descending = false)
        assertEquals("is:issue state:open sort:updated-asc", oldest.toString())
        assertFalse(oldest.descending)
        assertEquals(IssueSort.ThumbsDown, IssueQuery.parse("sort:reactions--1-desc").sort)
        assertEquals("is:issue state:open", oldest.sortedBy(IssueSort.Created, descending = true).toString())
    }

    @Test
    fun limitsTheSearchToIssuesOfTheRepository() {
        val repo = RepoId("cli", "cli")
        assertEquals("repo:cli/cli is:issue state:open", IssueQuery.Default.toSearch(repo))
        assertEquals("repo:cli/cli is:issue crash", IssueQuery.parse("crash").toSearch(repo))
        assertEquals("is:issue assignee:@me", IssueQuery.parse("assignee:@me").toSearch(null))
    }
}
