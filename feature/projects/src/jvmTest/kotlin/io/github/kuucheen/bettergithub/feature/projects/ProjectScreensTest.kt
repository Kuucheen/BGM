package io.github.kuucheen.bettergithub.feature.projects

import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import kotlin.test.Test
import kotlin.test.assertTrue
import org.koin.dsl.module

/** Screenshots with invented data. They only fail when a screen crashes or a change isn't sent. */
@OptIn(ExperimentalTestApi::class)
class ProjectScreensTest {
    private val github = FakeGitHub(ProjectFixture.responses)
    private val project = Route.Project("octo-org", 12, isOrg = true)

    private fun show(
        route: Route,
        theme: PrimerThemeName,
        name: String,
        github: FakeGitHub = this.github,
        prepare: ScreenTestScope.() -> Unit = {},
    ) =
        screenTest(route, projectsFeature, theme = theme, extraModule = module { single<GitHubClient> { github.client } }) {
            waitForContent()
            prepare()
            waitForContent()
            screenshot(name)
        }

    @Test
    fun list() = show(Route.UserProjects("octo-org"), PrimerThemeName.Dark, "projects")

    @Test
    fun board() = show(project, PrimerThemeName.Light, "board") {
        assertTrue(compose.onAllNodesWithText("Offline mode for boards and tables").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun table() = show(project.copy(view = 2), PrimerThemeName.Dark, "table")

    @Test
    fun roadmap() = show(project.copy(view = 3), PrimerThemeName.Light, "roadmap")

    @Test
    fun item() = show(project.copy(view = 2), PrimerThemeName.Dark, "item") {
        compose.onNodeWithText("Offline mode for boards and tables", substring = true).performClick()
    }

    @Test
    fun settings() = show(project, PrimerThemeName.Dark, "settings") { openFromMenu("Settings") }

    @Test
    fun updates() = show(project, PrimerThemeName.Light, "updates") { openFromMenu("Status updates") }

    @Test
    fun options() = show(project, PrimerThemeName.Light, "options") { compose.onNodeWithContentDescription("View options").performClick() }

    @Test
    fun missingScope() {
        val message = "Your token has not been granted the required scopes to execute this query. The 'projectV2' field requires one of " +
            "the following scopes: ['read:project'], but your token has only been granted the: ['repo'] scopes."
        val error = """{"errors":[{"type":"INSUFFICIENT_SCOPES","message":"$message"}]}"""
        show(project, PrimerThemeName.Dark, "missing-scope", FakeGitHub(mapOf("ProjectDetails" to error), scopes = "repo")) {
            compose.onNodeWithText("Sign in again").assertExists()
        }
    }

    @Test
    fun draggingACardChangesItsStatusAndPosition() = show(project, PrimerThemeName.Dark, "dragged") {
        val card = compose.onNodeWithText("Support swipe actions in every list").fetchSemanticsNode().boundsInRoot
        compose.onRoot().performTouchInput {
            down(card.center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, 30f))
        }
        // Holding the card at the right edge brings one column after the other.
        compose.onRoot().performTouchInput { moveTo(Offset(width - 10f, card.center.y)) }
        repeat(40) { compose.mainClock.advanceTimeBy(16) }
        waitForContent()
        screenshot("dragging")
        compose.onRoot().performTouchInput { up() }
        waitForContent()
        assertTrue(github.requests.any { "SetFieldValue" in it && "\"singleSelectOptionId\":\"done\"" in it }, "The status should change")
        assertTrue(github.requests.any { "\"MoveItem\"" in it }, "The position should change")
    }

    private fun ScreenTestScope.openFromMenu(entry: String) {
        compose.onAllNodesWithContentDescription("More options").onFirst().performClick()
        waitForContent()
        compose.onNodeWithText(entry).performClick()
    }
}
