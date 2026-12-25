package io.github.kuucheen.bettergithub.feature.reposettings.hooks

import io.github.kuucheen.bettergithub.feature.reposettings.FakeGitHub
import io.github.kuucheen.bettergithub.feature.reposettings.ModelTest
import io.github.kuucheen.bettergithub.feature.reposettings.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val HOOK = """{"id":1,"active":true,"events":["push"],
    "config":{"url":"https://example.com/hook","content_type":"json","insecure_ssl":"0","secret":"********"}}"""

@OptIn(ExperimentalCoroutinesApi::class)
class WebhookTest : ModelTest() {
    private val config = """{"url":"https://example.com/new","secret":"********"}"""
    private var fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/hooks/1" to HOOK, "/repos/octo/hello/hooks/1/config" to config))

    private suspend fun save(change: WebhookDraft.() -> WebhookDraft): WebhookModel {
        val model = WebhookModel(repo, 1, fake.client)
        model.form.loaded()
        model.edit(change)
        model.save(model.form.loaded())
        return model
    }

    /** GitHub removes the secret if it is missing from a configuration that is sent along with the events. */
    @Test
    fun changingEventsLeavesTheConfigurationAlone() = runTest(scheduler) {
        save { copy(events = setOf("push", "issues")) }
        advanceUntilIdle()
        val change = fake.changes.single()
        assertEquals("/repos/octo/hello/hooks/1", change.path)
        assertEquals(json("""{"active":true,"events":["push","issues"]}"""), change.body)
    }

    @Test
    fun changingTheAddressDoesNotTouchTheSecret() = runTest(scheduler) {
        val model = save { copy(url = "https://example.com/new") }
        advanceUntilIdle()
        assertTrue(model.done.value)
        val change = fake.changes.single()
        assertEquals("/repos/octo/hello/hooks/1/config", change.path)
        assertEquals(json("""{"url":"https://example.com/new"}"""), change.body)
    }

    @Test
    fun staysOpenWhenGitHubDropsTheSecret() = runTest(scheduler) {
        val unsigned = """{"url":"https://example.com/new"}"""
        fake = FakeGitHub(scheduler, mapOf("/repos/octo/hello/hooks/1" to HOOK, "/repos/octo/hello/hooks/1/config" to unsigned))
        val model = save { copy(url = "https://example.com/new") }
        advanceUntilIdle()
        assertFalse(model.done.value)
    }

    @Test
    fun createsWithTheWholeConfiguration() {
        val draft = WebhookDraft(url = "https://example.com", secret = "s3cret", verifiesSsl = false)
        assertEquals(
            json(
                """{"name":"web","active":true,"events":["push"],
                "config":{"url":"https://example.com","content_type":"json","insecure_ssl":"1","secret":"s3cret"}}""",
            ),
            draft.toCreateBody(),
        )
    }

    @Test
    fun needsAnAddressAndEvents() {
        assertFalse(WebhookDraft(url = "example.com").canSave)
        assertFalse(WebhookDraft(url = "https://example.com", events = emptySet()).canSave)
        assertTrue(WebhookDraft(url = "https://example.com").canSave)
    }
}
