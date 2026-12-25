package io.github.kuucheen.bettergithub.feature.home

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray

class ActivityTest {
    private var minute = 59

    /** Every event is a minute older than the one before, as in GitHub's response. */
    private fun event(type: String, actor: String, repo: String, payload: String = "{}"): String {
        val time = "2026-03-04T10:${(minute--).toString().padStart(2, '0')}:00Z"
        return """{"id":"$minute","type":"$type","actor":{"login":"$actor","avatar_url":"a"},"repo":{"name":"$repo"},"payload":$payload,"created_at":"$time"}"""
    }

    private fun feed(vararg events: String) = groupActivity(decodeEvents(Json.parseToJsonElement(events.joinToString(",", "[", "]")).jsonArray))

    @Test
    fun starsOfOnePersonShareACard() {
        val feed = feed(event("WatchEvent", "ann", "a/one"), event("WatchEvent", "ann", "a/two"), event("WatchEvent", "bob", "a/three"))
        assertEquals(listOf("ann starred 2 repositories", "bob starred a repository"), feed.map { it.sentence() })
    }

    @Test
    fun peopleStarringTheSameRepositoryShareACard() {
        val feed = feed(event("WatchEvent", "ann", "a/one"), event("WatchEvent", "bob", "a/one"), event("WatchEvent", "cat", "a/one"), event("WatchEvent", "dan", "a/one"))
        assertEquals(listOf("ann, bob and 2 others starred a repository"), feed.map { it.sentence() })
    }

    @Test
    fun onlyTheLatestStateOfAPullRequestIsShown() {
        val pull = """"pull_request":{"number":7}"""
        val feed = feed(
            event("PullRequestEvent", "ann", "a/one", """{"action":"merged",$pull}"""),
            event("PullRequestEvent", "ann", "a/one", """{"action":"labeled",$pull}"""),
            event("PullRequestEvent", "bob", "a/one", """{"action":"opened",$pull}"""),
        )
        assertEquals(listOf("ann merged a pull request"), feed.map { it.sentence() })
    }

    @Test
    fun releasesUseTheTagWhenTheyHaveNoName() {
        val feed = feed(event("ReleaseEvent", "ann", "a/one", """{"action":"published","release":{"tag_name":"v1.0","name":""}}"""))
        assertEquals("v1.0", assertIs<ActivitySubject.Release>(feed.single().subjects.single()).name)
    }

    @Test
    fun unreadableAndUninterestingEventsAreSkipped() {
        val feed = feed("""{"id":"1","type":"NewEvent"}""", event("CreateEvent", "ann", "a/one", """{"ref_type":"tag"}"""), event("ForkEvent", "ann", "a/one"))
        assertEquals(listOf("ann forked a repository"), feed.map { it.sentence() })
    }

    @Test
    fun commentsAreShownAsPlainText() {
        assertEquals("See this and code\nDone", "> quoted\n\nSee [this](https://a.b) and `code`<!-- hidden -->\n\n**Done** ![x](y)".asPreview())
    }
}
