package io.github.kuucheen.bettergithub.feature.notifications

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.createHttpClient
import io.github.kuucheen.bettergithub.core.testing.ScreenTestScope
import io.github.kuucheen.bettergithub.core.testing.liveScreenTest
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPermission
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.dsl.module

/** The inbox with made-up notifications about public repositories, whose states and comments are real. */
@OptIn(ExperimentalTestApi::class)
class InboxScreensLiveTest {
    private val threads = listOf(
        entry("15437", 4, "cli/cli", SubjectType.PullRequest, Reason.ReviewRequested, "fix(config): prefer per-user hosts.yml oauth_token over global keyring"),
        entry("15438", 25, "cli/cli", SubjectType.Issue, Reason.Mention, "`gh extension upgrade --all` reports \"already up to date\" when the version check failed"),
        entry("0", 50, "cli/cli", SubjectType.CheckSuite, Reason.CiActivity, "Tests workflow run failed for trunk branch"),
        entry("8843", 90, "primer/react", SubjectType.PullRequest, Reason.Assign, "[SelectPanel 4/8] Add the default-off configured API adapter"),
        entry("9252", 200, "primer/react", SubjectType.Issue, Reason.Author, "Avatar: a responsive `size` without a range draws the image at its natural size", unread = false),
        entry("10939", 1500, "JetBrains/kotlin", SubjectType.PullRequest, Reason.Comment, "[FIR2IR] Preserve explicit getter return types"),
        entry("10711", 1700, "JetBrains/kotlin", SubjectType.PullRequest, Reason.StateChange, "KAPT: Run annotation processors over classfiles", unread = false),
        entry("1", 6000, "square/okio", SubjectType.Release, Reason.Subscribed, "okio-parent-3.17.0"),
        entry("2", 9000, "square/okio", SubjectType.DependabotAlerts, Reason.SecurityAlert, "Your repository has dependencies with security vulnerabilities"),
    )

    private fun entry(number: String, minutesAgo: Int, repo: String, type: SubjectType, reason: Reason, title: String, unread: Boolean = true): NotificationThread {
        val path = if (type == SubjectType.PullRequest) "pulls" else "issues"
        val url = "https://api.github.com/repos/$repo/$path/$number".takeIf { type.isNumbered }
        val thread = thread(number, title, repo, type, reason, unread, url = url)
        val owner = NotificationThread.Owner(thread.repo.owner, "https://github.com/${thread.repo.owner}.png?size=96")
        return thread.copy(updatedAt = Clock.System.now() - minutesAgo.minutes, repository = NotificationThread.Repository(repo, owner = owner))
    }

    private val watching = listOf("cli" to "cli", "primer" to "react", "JetBrains" to "kotlin").joinToString(
        prefix = """{"data":{"viewer":{"__typename":"User","id":"U","watching":{"totalCount":3,"pageInfo":{"hasNextPage":false,"endCursor":null},"nodes":[""",
        postfix = "]}}}}",
    ) { (owner, name) ->
        """{"__typename":"Repository","id":"$name","name":"$name","isPrivate":false,"viewerSubscription":"SUBSCRIBED",
            "owner":{"__typename":"Organization","id":"$owner","login":"$owner","avatarUrl":"https://github.com/$owner.png?size=96"}}"""
    }

    /** Everything but the inbox and the watched repositories comes from github.com. */
    private fun httpClient(inbox: List<NotificationThread>): HttpClient {
        val real = createHttpClient()
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        return HttpClient(
            MockEngine { request ->
                val body = request.body.toByteArray()
                when {
                    request.url.encodedPath == "/notifications" -> {
                        val isDone = request.url.parameters["is_done"] == "true"
                        val all = request.url.parameters["all"] == "true"
                        respond(GitHubClient.json.encodeToString(inbox.filter { !isDone && (all || it.unread) }), headers = json)
                    }
                    "WatchedRepositories" in body.decodeToString() -> respond(watching, headers = json)
                    else -> {
                        val response = real.request(request.url) {
                            method = request.method
                            request.body.contentType?.let(::contentType)
                            setBody(body)
                        }
                        respond(response.readRawBytes(), response.status, json)
                    }
                }
            },
        )
    }

    private class FakePlatform(permission: NotificationPermission) : NotificationPlatform {
        override val permission = MutableStateFlow(permission)
        override fun requestPermission() = Unit
        override fun openSystemSettings() = Unit
        override fun updateSchedule() = Unit
        override fun dismiss(threadIds: Collection<String>) = Unit
    }

    private fun inboxTest(
        route: Route,
        theme: PrimerThemeName,
        inbox: List<NotificationThread> = threads,
        permission: NotificationPermission = NotificationPermission.Granted,
        test: ScreenTestScope.() -> Unit,
    ) {
        val overrides = module {
            single<HttpClient> { httpClient(inbox) }
            single<NotificationPlatform> { FakePlatform(permission) }
        }
        liveScreenTest(route, notificationsFeature, theme = theme, extraModule = overrides) {
            waitForContent()
            test()
        }
    }

    @Test
    fun swipeAndUndo() = inboxTest(Route.Inbox, PrimerThemeName.Dark) {
        screenshot("inbox")
        val title = "Tests workflow run failed for trunk branch"
        compose.onNode(hasText(title)).performTouchInput { swipeRight() }
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText("Undo")).assertExists()
        screenshot("inbox-undo")
        compose.onNode(hasText("Undo")).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun groupAndSelect() = inboxTest(Route.Inbox, PrimerThemeName.Light, permission = NotificationPermission.NotAsked) {
        screenshot("inbox-offer")
        compose.onNode(hasText("Group by: Date")).performScrollTo().performClick()
        compose.waitForIdle()
        val options = compose.onAllNodes(hasText("Repository"))
        options[options.fetchSemanticsNodes().size - 1].performClick()
        compose.waitForIdle()
        compose.onNode(hasText(threads[1].subject.title.replace("`", ""))).performTouchInput { longClick() }
        compose.onNode(hasText("1 selected")).assertExists()
        waitForContent(settleMillis = 300)
        screenshot("inbox-selection")
    }

    @Test
    fun filterByText() = inboxTest(Route.Inbox, PrimerThemeName.Light) {
        compose.onNode(hasContentDescription("Search")).performClick()
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput("repo:square/okio reason:mention")
        waitForContent(settleMillis = 300)
        screenshot("inbox-no-match")
        compose.onNode(hasContentDescription("Close search")).performClick()
        compose.onNode(hasContentDescription("Clear filters")).performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Tests workflow run failed for trunk branch")).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun returningToSearchLeavesTheKeyboardClosed() = inboxTest(Route.Inbox, PrimerThemeName.Dark) {
        compose.onNode(hasContentDescription("Search")).performClick()
        // Open a read thread so the read-only proxy never needs to mark it as read.
        val read = threads.first { !it.unread && "processors" in it.subject.title }
        compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput("processors")
        waitForContent(settleMillis = 300)
        compose.onNode(hasText(read.subject.title)).performClick()
        compose.waitUntil(timeoutMillis = 5_000) { navigator.stack.size > 1 }
        compose.runOnIdle { navigator.back() }
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        compose.onNode(hasContentDescription("Close search")).performClick()
        compose.onNode(hasText("processors")).assertExists()
        screenshot("inbox-word-filter")
    }

    @Test
    fun returningToInboxKeepsPosition() = inboxTest(Route.Inbox, PrimerThemeName.Dark) {
        fun list() = compose.onNode(hasScrollToIndexAction())
        fun offset() = list().fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        list().performScrollToIndex(6)
        val before = offset()
        assertTrue(before > 0f)
        compose.runOnIdle { navigator.navigate(Route.NotificationSettings) }
        compose.waitForIdle()
        compose.runOnIdle { navigator.back() }
        compose.waitForIdle()
        assertEquals(before, offset())
    }

    @Test
    fun filters() = inboxTest(Route.Inbox, PrimerThemeName.Dark) {
        compose.onNode(hasText("Filters")).performClick()
        waitForContent(settleMillis = 300)
        screenshot("inbox-filters")
    }

    @Test
    fun emptyInbox() = inboxTest(Route.Inbox, PrimerThemeName.Dark, inbox = emptyList()) { screenshot("inbox-empty") }

    @Test
    fun settings() = inboxTest(Route.NotificationSettings, PrimerThemeName.Dark, permission = NotificationPermission.Denied) {
        screenshot("notification-settings")
        compose.onNode(hasText("Watching")).performClick()
        waitForContent()
        screenshot("watching")
    }
}
