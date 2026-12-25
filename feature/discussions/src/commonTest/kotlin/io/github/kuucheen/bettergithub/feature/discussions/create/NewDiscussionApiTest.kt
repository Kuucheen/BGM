package io.github.kuucheen.bettergithub.feature.discussions.create

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.discussions.FakeGitHub
import io.github.kuucheen.bettergithub.feature.discussions.detail.DiscussionApi
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class NewDiscussionApiTest {
    @Test
    fun repliesNameTheirComment() = runTest {
        // The answer has no comment, which is fine because only the request matters here.
        val github = FakeGitHub("""{"data":{"addDiscussionComment":null}}""")
        assertFailsWith<GitHubException> { DiscussionApi(github.client).comment("D1", "Hi", replyTo = "DC1") }
        assertContains(github.requests.single(), """"variables":{"discussionId":"D1","body":"Hi","replyTo":"DC1"}""")
    }

    @Test
    fun rendersExplanationsWithASingleRequest() = runTest {
        val github = FakeGitHub("<p>One</p>\n<p dir=\"auto\">bettergithub-next-text</p>\n<p>Two</p>")
        val html = NewDiscussionApi(RepoId("octo", "app"), github.client).render(listOf("One", "Two"))
        assertEquals(listOf("<p>One</p>", "<p>Two</p>"), html.values.map { it.trim() })
        assertEquals(1, github.requests.size)
    }
}
