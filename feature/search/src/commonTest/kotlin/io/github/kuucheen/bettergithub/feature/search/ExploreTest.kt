package io.github.kuucheen.bettergithub.feature.search

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.search.explore.ExploreDocument
import io.github.kuucheen.bettergithub.feature.search.explore.StarredRelease
import io.github.kuucheen.bettergithub.feature.search.explore.StarredRepository
import io.github.kuucheen.bettergithub.feature.search.explore.TrendingPeriod
import io.github.kuucheen.bettergithub.feature.search.explore.byTurns
import io.github.kuucheen.bettergithub.feature.search.explore.collectionOf
import io.github.kuucheen.bettergithub.feature.search.explore.favoriteTopics
import io.github.kuucheen.bettergithub.feature.search.explore.helpWantedSearch
import io.github.kuucheen.bettergithub.feature.search.explore.recentReleases
import io.github.kuucheen.bettergithub.feature.search.explore.rotated
import io.github.kuucheen.bettergithub.feature.search.explore.trendingPage
import io.github.kuucheen.bettergithub.feature.search.explore.trendingSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class ExploreTest {
    private val now = Instant.parse("2026-03-31T12:00:00Z")

    private fun starred(name: String, vararg topics: String, released: String? = null): StarredRepository {
        val repo = RepoId("octo", name)
        return StarredRepository(repo, topics.toList(), released?.let { StarredRelease(repo, "", name, "v1", Instant.parse(it)) })
    }

    @Test
    fun trendingLooksForNewRepositories() {
        val today = LocalDate(2026, 3, 31)
        assertEquals("created:>=2026-03-30 sort:stars-desc", trendingSearch(TrendingPeriod.Day, SearchQuery(), today))
        assertEquals(
            "language:\"Jupyter Notebook\" created:>=2026-02-28 sort:stars-desc",
            trendingSearch(TrendingPeriod.Month, SearchQuery.parse("language:\"Jupyter Notebook\""), today),
        )
    }

    @Test
    fun trendingOnTheWebsiteHasTheSamePeriodAndLanguage() {
        assertEquals("https://github.com/trending?since=weekly", trendingPage("https://github.com/trending", TrendingPeriod.Week, null))
        assertEquals("https://github.com/trending/c%23?since=daily", trendingPage("https://github.com/trending", TrendingPeriod.Day, "C#"))
        assertEquals(
            "https://github.com/trending/jupyter-notebook?since=daily",
            trendingPage("https://github.com/trending", TrendingPeriod.Day, "Jupyter Notebook"),
        )
    }

    @Test
    fun favoriteTopicsAreSharedByStarredRepositories() {
        val stars = listOf(
            starred("a", "cli", "kotlin", "hacktoberfest"),
            starred("b", "kotlin", "hacktoberfest"),
            starred("c", "kotlin", "cli", "go"),
        )
        assertEquals(listOf("kotlin", "cli"), stars.favoriteTopics())
        assertEquals(listOf("kotlin"), stars.favoriteTopics(count = 1))
    }

    @Test
    fun onlyRecentReleasesAreShownNewestFirst() {
        val stars = listOf(
            starred("old", released = "2026-01-01T00:00:00Z"),
            starred("none"),
            starred("new", released = "2026-03-20T00:00:00Z"),
            starred("newest", released = "2026-03-30T00:00:00Z"),
        )
        assertEquals(listOf("newest", "new"), stars.recentReleases(now).map { it.name })
    }

    @Test
    fun helpIsSearchedInStarredRepositories() {
        assertNull(emptyList<StarredRepository>().helpWantedSearch())
        assertEquals(
            "is:issue is:open no:assignee (label:\"good first issue\" OR label:\"help wanted\") (repo:octo/a OR repo:octo/b) sort:created-desc",
            listOf(starred("a"), starred("b")).helpWantedSearch(),
        )
    }

    @Test
    fun listsAreMixedByTurns() {
        assertEquals(listOf(1, 4, 5, 2, 6, 3), byTurns(listOf(listOf(1, 2, 3), listOf(4), listOf(5, 6))))
        assertEquals(emptyList(), byTurns(emptyList<List<Int>>()))
        assertEquals(listOf(3, 1, 2), listOf(1, 2, 3).rotated(day = 5))
    }

    @Test
    fun collectionsContainRepositoriesAndLinks() {
        val page = ExploreDocument.parse(
            "---\nitems:\n- octo/app\n- https://example.com/tool\ndisplay_name: Tools\n---\nFor [work](https://example.com)\nand play.",
        )
        val collection = collectionOf("tools", page)!!
        assertEquals("Tools", collection.title)
        assertEquals("For work and play.", collection.description)
        assertEquals(listOf(RepoId("octo", "app")), collection.repositories)
        assertEquals(listOf("https://example.com/tool"), collection.links)
        assertNull(collectionOf("empty", ExploreDocument.parse("Nothing")))
    }
}
