package io.github.kuucheen.bettergithub.feature.discussions.list

import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class DiscussionFiltersTest {
    private val repo = RepoId("cli", "cli")
    private val now = Instant.parse("2026-03-10T12:00:00Z")

    @Test
    fun startsWithOpenDiscussionsByActivity() {
        assertEquals("repo:cli/cli is:open sort:updated-desc", DiscussionFilters().toSearch(repo, null, now))
    }

    @Test
    fun combinesAllFilters() {
        val filters = DiscussionFilters(
            text = " crash ",
            category = "q-a",
            status = DiscussionStatus.Unanswered,
            labels = listOf(LabelUi("1", "help wanted", "ffffff"), LabelUi("2", "say \"hi\"", "ffffff")),
            author = "octocat",
            sort = DiscussionSort.TopWeek,
        )
        assertEquals(
            "repo:cli/cli is:unanswered category:\"Q&A\" author:octocat label:\"help wanted\" label:\"say \\\"hi\\\"\" " +
                "created:>=2026-03-03 sort:top crash",
            filters.toSearch(repo, "Q&A", now),
        )
    }

    @Test
    fun showsEverythingTheViewerWrote() {
        val filters = DiscussionFilters.forMine(MyDiscussions.Commented)
        assertEquals("commenter:@me sort:updated-desc", filters.toSearch(null, null, now))
        assertTrue(filters.isDefault)
    }

    @Test
    fun clearingKeepsTheOrder() {
        val filters = DiscussionFilters(author = "octocat", sort = DiscussionSort.Top)
        assertFalse(filters.isDefault)
        assertEquals(DiscussionFilters(sort = DiscussionSort.Top), filters.cleared())
        assertTrue(filters.cleared().isDefault)
    }

    @Test
    fun offersTypedAuthors() {
        assertEquals(listOf("@me", "octocat", "hubot"), authorOptions("", null, listOf("octocat", "hubot")))
        assertEquals(listOf("octocat", "octo"), authorOptions("@octo", null, listOf("octocat", "hubot")))
        assertEquals(emptyList(), authorOptions("not a login", null, listOf("octocat")))
    }
}
