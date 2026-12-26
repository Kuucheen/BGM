package io.github.kuucheen.bettergithub.feature.widgets

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class WidgetUpdaterTest {
    private val inbox = WidgetKey(WidgetKind.Inbox)
    private val thread = """
        {"id":"1","reason":"mention","unread":true,"updated_at":"2026-12-20T10:00:00Z","repository":{"full_name":"cli/cli"},
        "subject":{"title":"Hello","type":"Issue","url":"https://api.github.com/repos/cli/cli/issues/1"}}
    """
    private var status = HttpStatusCode.OK
    private var body = "[$thread]"
    private var link = headersOf()
    private var beforeAnswer = {}
    private val app: FakeApp = FakeApp(
        HttpClient(
            MockEngine {
                beforeAnswer()
                respond(body, status, link)
            },
        ),
    )

    private val palette = WidgetPalette(0, 0, emptyMap(), emptyList())
    private fun setup(accountId: String?) = WidgetSetup(accountId, "https://github.com", palette, palette)

    @Test
    fun keepsContentWhileGitHubIsNotReachable() = runTest {
        assertTrue(app.updater.update(setOf(inbox)))
        val content = assertNotNull(app.store.content(inbox))
        assertEquals("1", content.count)
        assertEquals("Mentioned", content.rows.single().status)

        status = HttpStatusCode.BadGateway
        assertFalse(app.updater.update(setOf(inbox)))
        assertEquals(content, app.store.content(inbox))
    }

    @Test
    fun explainsWhatWaitingCannotSolve() = runTest {
        status = HttpStatusCode.Forbidden
        body = """{"message":"Resource not accessible by personal access token"}"""
        assertTrue(app.updater.update(setOf(inbox)), "Trying again doesn't help")
        assertEquals("Resource not accessible by personal access token", app.store.content(inbox)?.problem)
    }

    @Test
    fun saysWhenThereAreMoreThanFitOnAPage() = runTest {
        link = headersOf(HttpHeaders.Link, """<https://api.github.com/notifications?page=2>; rel="next"""")
        app.updater.update(setOf(inbox))
        assertEquals("1+", app.store.content(inbox)?.count)
    }

    @Test
    fun neverShowsTheContentOfAnotherAccount() = runTest {
        app.store.setUp(setup(mona.id))
        beforeAnswer = { app.accounts.switchTo(hubot.id) }
        app.updater.update(setOf(inbox))
        assertNull(app.store.content(inbox), "The answer came after the switch")

        app.updater.update(setOf(inbox))
        assertNotNull(app.store.content(inbox))
        assertTrue(app.store.setUp(setup(null)))
        assertNull(app.store.content(inbox))
        assertFalse(app.store.setUp(setup(null)), "Nothing is new")
    }

    @Test
    fun repositoriesAreFoundWhateverTheirCase() {
        app.store.put(WidgetKey(WidgetKind.Runs, "JetBrains/Kotlin"), WidgetContent(5))
        assertEquals(5, app.store.content(WidgetKey(WidgetKind.Runs, "jetbrains/kotlin"))?.loadedAt)
        assertNull(app.store.content(WidgetKey(WidgetKind.OpenIssues, "jetbrains/kotlin")))
    }
}
