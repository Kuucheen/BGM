package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.feature.notifications.background.CheckResult
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationCheck
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences.Companion.set
import io.github.kuucheen.bettergithub.feature.notifications.background.SeenThreads
import io.github.kuucheen.bettergithub.feature.notifications.background.inboxChanges
import io.github.kuucheen.bettergithub.feature.notifications.background.isBetween
import io.github.kuucheen.bettergithub.feature.notifications.background.toAlert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalTime

class NotificationCheckTest {
    @Test
    fun announcesEveryUpdateOnce() = runTest {
        val gitHub = FakeGitHub(StandardTestDispatcher(testScheduler))
        val settings = AppSettings(gitHub.settings)
        val preferences = NotificationPreferences(settings)
        val check = NotificationCheck(gitHub.accounts, preferences, SeenThreads(settings))
        val old = thread("1", hoursAgo = 5)
        val news = thread("2", hoursAgo = 1)

        gitHub.inbox = listOf(old)
        assertEquals(CheckResult(), check.run(), "The first check only takes stock")
        gitHub.inbox = listOf(news, old)
        assertEquals(listOf("2"), check.run().alerts.map { it.threadId })
        assertEquals(CheckResult(), check.run())

        gitHub.inbox = listOf(old.copy(updatedAt = noon))
        val result = check.run()
        assertEquals(listOf("1"), result.alerts.map { it.threadId })
        assertEquals(setOf("2"), result.outdated)
    }

    @Test
    fun respectsWhatTheUserWants() = runTest {
        val gitHub = FakeGitHub(StandardTestDispatcher(testScheduler))
        val settings = AppSettings(gitHub.settings)
        val preferences = NotificationPreferences(settings)
        val check = NotificationCheck(gitHub.accounts, preferences, SeenThreads(settings))
        check.run()
        gitHub.inbox = listOf(
            thread("0", reason = Reason.Assign),
            thread("1", reason = Reason.Subscribed),
            thread("2", reason = Reason.CiActivity),
        )
        preferences.mutedCategories.set(ReasonCategory.Actions.name, present = true)
        assertEquals(listOf("0"), check.run().alerts.map { it.threadId })

        gitHub.inbox = gitHub.inbox.map { it.copy(updatedAt = it.updatedAt + 1.hours) }
        preferences.mutedAccounts.set(mona.id, present = true)
        assertEquals(CheckResult(), check.run())
    }

    @Test
    fun olderThreadsMayBeOnTheNextPage() {
        val seen = mapOf("new" to noon, "old" to noon - 9.hours)
        val newest = listOf(thread("other", hoursAgo = 3))
        assertEquals(setOf("new"), inboxChanges(seen, newest, isComplete = false).gone)
        assertEquals(setOf("new", "old"), inboxChanges(seen, newest, isComplete = true).gone)
    }

    @Test
    fun describesWhatHappened() {
        val details = SubjectDetails(ThreadState.IssueOrPull(SubjectState.IssueOpen), Activity("hubot", "avatar", Activity.COMMENTED, "Looks good"))
        val alert = thread("7").toAlert(mona, null, details, "https://github.com/cli/cli/issues/7")
        assertEquals("hubot: Looks good", alert.text)
        assertEquals("cli/cli #7", alert.origin)
        assertTrue(alert.canReply)
        val build = thread("8", type = SubjectType.CheckSuite, reason = Reason.CiActivity, url = null).toAlert(mona, "mona", null, "")
        assertEquals("CI activity", build.text)
        assertFalse(build.canReply)
    }

    @Test
    fun quietHoursSpanMidnight() {
        assertTrue(LocalTime(23, 0).isBetween(22 * 60, 7 * 60))
        assertTrue(LocalTime(6, 59).isBetween(22 * 60, 7 * 60))
        assertFalse(LocalTime(7, 0).isBetween(22 * 60, 7 * 60))
        assertFalse(LocalTime(12, 0).isBetween(13 * 60, 14 * 60))
    }
}
