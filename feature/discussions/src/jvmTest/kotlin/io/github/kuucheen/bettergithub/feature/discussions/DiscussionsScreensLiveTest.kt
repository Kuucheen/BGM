package io.github.kuucheen.bettergithub.feature.discussions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DiscussionsScreensLiveTest {
    private val nextJs = RepoId("vercel", "next.js")
    private val cli = RepoId("cli", "cli")

    @Test
    fun list() = liveScreenTest(Route.Discussions(nextJs), discussionsFeature) {
        waitForContent()
        screenshot("list")
    }

    @Test
    fun category() = liveScreenTest(Route.Discussions(cli, "q-a"), discussionsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("list-category")
    }

    @Test
    fun answerInAReply() = liveScreenTest(Route.Discussion(cli, 8794), discussionsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Go to answer"))
        screenshot("answered")
        compose.onNodeWithText("Go to answer").performClick()
        waitForContent()
        compose.onAllNodesWithText("Write a reply").onFirst().performScrollTo().performClick()
        waitForContent()
        screenshot("reply")
    }

    @Test
    fun poll() = liveScreenTest(Route.Discussion(nextJs, 59373), discussionsFeature, heightDp = 1800) {
        waitForContent()
        compose.onNodeWithText("Show results").performClick()
        screenshot("poll")
    }

    @Test
    fun linkedReply() = liveScreenTest(Route.Discussion(nextJs, 37136, commentId = 3957332), discussionsFeature) {
        waitForContent(settleMillis = 6_000)
        screenshot("linked-reply")
    }

    @Test
    fun sortedByUpvotes() = liveScreenTest(
        Route.Discussion(nextJs, 37136),
        discussionsFeature,
        theme = PrimerThemeName.Light,
        heightDp = 1200,
    ) {
        waitForContent()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Oldest"))
        compose.onNodeWithText("Oldest").performClick()
        compose.onNodeWithText("Top").performClick()
        waitForContent(settleMillis = 4_000)
        screenshot("sorted-by-upvotes")
    }

    @Test
    fun chooseCategory() = liveScreenTest(Route.NewDiscussion(cli), discussionsFeature) {
        waitForContent()
        screenshot("new-choose")
    }

    @Test
    fun form() = liveScreenTest(Route.NewDiscussion(nextJs, "help"), discussionsFeature, theme = PrimerThemeName.Light, heightDp = 1300) {
        waitForContent()
        screenshot("new-form")
    }
}
