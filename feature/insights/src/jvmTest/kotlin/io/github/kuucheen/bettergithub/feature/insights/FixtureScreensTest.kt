package io.github.kuucheen.bettergithub.feature.insights

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.screenTest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.content.TextContent
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.koin.dsl.module

/** Traffic and alerts are only visible to maintainers, and statistics are not always ready, so these tests answer with [Fixtures]. */
@OptIn(ExperimentalTestApi::class)
class FixtureScreensTest {
    private val repo = RepoId("octo", "app")
    private val changes = mutableListOf<String>()
    private var hasSecretScanning = true
    private var countingRequests = 0

    private val server = module {
        single {
            HttpClient(
                MockEngine { request ->
                    val sent = (request.body as? TextContent)?.text.orEmpty()
                    val path = request.url.encodedPath.removePrefix("/repos/octo/app/")
                    if (request.method == HttpMethod.Patch) changes += "$path $sent"
                    val body = when {
                        request.method == HttpMethod.Patch -> Fixtures.DISMISSED.replaceFirst("\"open\"", "\"dismissed\"")
                        path == "/markdown" -> Fixtures.MARKDOWN
                        path == "/graphql" -> if ("SecurityOverview" in sent) Fixtures.security else Fixtures.header
                        path == "secret-scanning/alerts" && !hasSecretScanning -> null
                        // GitHub starts counting with the first request, and has nothing to show for it yet.
                        path == "stats/code_frequency" -> if (countingRequests++ == 0) "{}" else Fixtures.codeFrequency
                        else -> Fixtures.answers[path]
                    }
                    val missing = if (path == "secret-scanning/alerts") "Secret scanning is disabled on this repository." else "Not Found"
                    respond(body ?: """{"message":"$missing"}""", if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                },
            )
        }
        single<SessionProvider> { SessionProvider { Session(GitHubHost.GitHubCom, "token", "insights-test") } }
    }

    private fun show(route: Route, light: Boolean = false, act: ScreenTestScope.() -> Unit) =
        screenTest(route, insightsFeature, theme = if (light) PrimerThemeName.Light else PrimerThemeName.Dark, extraModule = server) {
            waitForContent(settleMillis = 600)
            act()
        }

    private fun ScreenTestScope.open(text: String) {
        compose.onNodeWithText(text).performScrollTo().performClick()
        waitForContent(settleMillis = 600)
    }

    @Test
    fun traffic() = show(Route.Insights(repo)) {
        open("Traffic")
        screenshot("traffic")
    }

    @Test
    fun statisticsAreAskedForUntilTheyAreCounted() = show(Route.Insights(repo)) {
        open("Code frequency")
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(hasText("additions")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(2, countingRequests)
        compose.onNode(hasContentDescription("Chart of", substring = true)).performTouchInput { click(percentOffset(0.8f, 0.5f)) }
        waitForContent(settleMillis = 600)
        compose.onNodeWithText("Week of", substring = true).assertExists()
        screenshot("code-frequency-touched")
    }

    @Test
    fun dependabotAlertsCanBeDismissed() = show(Route.Security(repo)) {
        screenshot("security-maintainer")
        open("Dependabot alerts")
        screenshot("alerts")
        compose.onNodeWithText("Files can be written", substring = true).performClick()
        waitForContent(settleMillis = 600)
        screenshot("alert-dependabot")
        compose.onNodeWithText("Dismiss alert").performClick()
        waitForContent(settleMillis = 600)
        compose.onNodeWithText("Risk is tolerable to this project").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Only unpacks our own archives")
        screenshot("alert-dismiss")
        compose.onAllNodes(hasText("Dismiss alert")).onLast().performClick()
        waitForContent(settleMillis = 600)
        assertEquals(
            listOf("""dependabot/alerts/12 {"state":"dismissed","dismissed_reason":"tolerable_risk","dismissed_comment":"Only unpacks our own archives"}"""),
            changes,
        )
        compose.onNodeWithText("Reopen alert").assertExists()
        screenshot("alert-dismissed")
        compose.onNode(hasContentDescription("Back")).performClick()
        waitForContent(settleMillis = 600)
        compose.onNodeWithText("No open alerts").assertExists()
    }

    @Test
    fun codeScanning() = show(Route.Security(repo), light = true) {
        open("Code scanning")
        compose.onNodeWithText("Database query built", substring = true).performClick()
        waitForContent(settleMillis = 600)
        screenshot("alert-code")
    }

    @Test
    fun secretsAreNotShown() = show(Route.Security(repo)) {
        open("Secret scanning")
        compose.onNodeWithText("GitHub Personal Access Token").performClick()
        waitForContent(settleMillis = 600)
        compose.onNodeWithText("The secret itself is only shown on the website.").assertExists()
        screenshot("alert-secret")
    }

    @Test
    fun secretScanningIsOff() = show(Route.Security(repo).also { hasSecretScanning = false }, light = true) {
        open("Secret scanning")
        compose.onNodeWithText("Secret scanning is turned off").assertExists()
        screenshot("alerts-off")
    }

    @Test
    fun report() = show(Route.Security(repo), light = true) {
        open("Report a vulnerability")
        screenshot("report")
    }
}
