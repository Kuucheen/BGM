package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.feature.notifications.inbox.LocalChanges
import io.github.kuucheen.bettergithub.feature.notifications.inbox.Triage
import io.github.kuucheen.bettergithub.feature.notifications.inbox.TriageAction
import io.github.kuucheen.bettergithub.feature.notifications.inbox.TriageStep
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class TriageTest {
    private val one = thread("1")
    private val two = thread("2", hoursAgo = 1)

    private fun triageTest(test: suspend TestScope.(FakeGitHub, Triage) -> Unit) = runTest {
        val gitHub = FakeGitHub(StandardTestDispatcher(testScheduler))
        test(gitHub, Triage(gitHub.accounts, gitHub.client, platform = null, scope = backgroundScope))
    }

    @Test
    fun newActivityBringsAThreadBack() {
        val changes = LocalChanges() + TriageStep(TriageAction.Done, listOf(one)) + TriageStep(TriageAction.Read, listOf(two))
        assertNull(changes.applyTo(one))
        assertEquals(false, changes.applyTo(two)?.unread)
        assertNotNull(changes.applyTo(one.copy(updatedAt = one.updatedAt + 1.hours)))
        assertEquals(true, changes.applyTo(two.copy(updatedAt = two.updatedAt + 2.hours))?.unread)
    }

    @Test
    fun nothingIsSentAfterUndo() = triageTest { gitHub, triage ->
        triage.perform(TriageStep(TriageAction.Done, listOf(one)))
        assertNull(triage.changes.value.applyTo(one))
        triage.undo()
        advanceTimeBy(1.hours)
        assertEquals(one, triage.changes.value.applyTo(one))
        assertEquals(emptyList(), gitHub.changes)
    }

    @Test
    fun sendsWhenTheTimeToUndoIsOver() = triageTest { gitHub, triage ->
        gitHub.status = HttpStatusCode.NoContent
        triage.perform(TriageStep(TriageAction.Ignore, listOf(one)))
        // Doing something else ends the time to undo the first.
        triage.perform(TriageStep(TriageAction.Read, listOf(one, two), everything = true))
        advanceTimeBy(1.hours)
        triage.perform(TriageStep(TriageAction.Unsubscribe, listOf(two)))
        advanceTimeBy(1.hours)
        val threads = "/notifications/threads"
        assertEquals(
            listOf(
                """PUT $threads/1/subscription {"ignored":true}""",
                "DELETE $threads/1",
                """PUT /notifications {"last_read_at":"2026-03-10T12:00:01Z","read":true}""",
                "DELETE $threads/2/subscription",
                "DELETE $threads/2",
            ),
            gitHub.changes,
        )
    }

    @Test
    fun switchingAccountsDoesNotChangeWhoseNotificationsAreMeant() = runTest {
        val gitHub = FakeGitHub(StandardTestDispatcher(testScheduler), listOf(mona, hubot))
        val triage = Triage(gitHub.accounts, gitHub.client, platform = null, scope = backgroundScope)
        gitHub.status = HttpStatusCode.NoContent
        triage.perform(TriageStep(TriageAction.Done, listOf(one)))
        gitHub.accounts.switchTo(hubot.id)
        advanceTimeBy(1.hours)
        assertEquals(listOf<String?>("token:${mona.id}"), gitHub.tokens)
    }

    @Test
    fun failuresBringNotificationsBack() = triageTest { gitHub, triage ->
        gitHub.status = HttpStatusCode.Forbidden
        triage.perform(TriageStep(TriageAction.Done, listOf(one, two)))
        triage.commit()
        val message = triage.errors.first()
        assertEquals(true, message.startsWith("2 notifications couldn't be marked as done."), message)
        assertEquals(one, triage.changes.value.applyTo(one))
        assertEquals(listOf("DELETE /notifications/threads/1"), gitHub.changes)
        advanceUntilIdle()
    }
}
