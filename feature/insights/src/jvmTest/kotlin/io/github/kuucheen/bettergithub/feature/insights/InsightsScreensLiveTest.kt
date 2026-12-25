package io.github.kuucheen.bettergithub.feature.insights

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class InsightsScreensLiveTest {
    private val cli = RepoId("cli", "cli")
    private val kotlin = RepoId("JetBrains", "kotlin")
    private val okio = RepoId("square", "okio")

    private fun insights(repo: RepoId, topic: InsightsTopic, name: String, light: Boolean = false, then: ScreenTestScope.() -> Unit = {}) =
        liveScreenTest(Route.Insights(repo), insightsFeature, theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark) {
            waitForContent(settleMillis = 600)
            compose.onNodeWithText(topic.title).performClick()
            waitForContent(settleMillis = 2_500)
            then()
            screenshot(name)
        }

    private fun ScreenTestScope.touchChart(fraction: Float) {
        compose.onAllNodes(hasContentDescription("Chart of", substring = true)).onFirst()
            .performTouchInput { click(percentOffset(fraction, 0.5f)) }
        compose.mainClock.advanceTimeBy(500)
    }

    @Test
    fun overview() = liveScreenTest(Route.Insights(cli), insightsFeature) {
        waitForContent()
        screenshot("insights")
    }

    @Test
    fun pulse() = insights(cli, InsightsTopic.Pulse, "pulse", light = true)

    @Test
    fun pulseOfLargeRepository() = insights(kotlin, InsightsTopic.Pulse, "pulse-kotlin")

    @Test
    fun contributors() = insights(okio, InsightsTopic.Contributors, "contributors") { touchChart(0.4f) }

    @Test
    fun commits() = insights(cli, InsightsTopic.Commits, "commits", light = true) { touchChart(0.7f) }

    @Test
    fun codeFrequency() = insights(RepoId("square", "okhttp"), InsightsTopic.CodeFrequency, "code-frequency")

    @Test
    fun tooManyCommits() = insights(cli, InsightsTopic.CodeFrequency, "code-frequency-off")

    @Test
    fun stars() = insights(cli, InsightsTopic.Stars, "stars") { touchChart(0.6f) }

    @Test
    fun allStars() = insights(cli, InsightsTopic.Stars, "stars-all", light = true) {
        compose.onNodeWithText("All time").performClick()
        waitForContent(settleMillis = 4_000)
    }

    @Test
    fun policy() = liveScreenTest(Route.Security(kotlin), insightsFeature) {
        waitForContent()
        compose.onNodeWithText("Security policy").performClick()
        waitForContent()
        screenshot("policy")
    }

    @Test
    fun community() = insights(kotlin, InsightsTopic.Community, "community", light = true)

    @Test
    fun dependencies() = insights(cli, InsightsTopic.Dependencies, "dependencies")

    @Test
    fun security() = liveScreenTest(Route.Security(cli), insightsFeature, theme = PrimerThemeName.Light) {
        waitForContent()
        screenshot("security")
        compose.onNodeWithText("Advisories").performClick()
        waitForContent()
        screenshot("advisories")
        compose.onNodeWithText("Verbose and debug HTTP logging", substring = true).performClick()
        waitForContent()
        screenshot("advisory")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Credits"))
        waitForContent()
        screenshot("advisory-end")
    }
}
