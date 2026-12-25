package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgWebhook
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.UsageSummary
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.formatDollars
import io.github.kuucheen.bettergithub.feature.profile.overview.ActivityEntry
import io.github.kuucheen.bettergithub.feature.profile.overview.ActivitySubject
import io.github.kuucheen.bettergithub.feature.profile.overview.ContributionDay
import io.github.kuucheen.bettergithub.feature.profile.overview.Contributions
import io.github.kuucheen.bettergithub.feature.profile.overview.MonthLabel
import io.github.kuucheen.bettergithub.feature.profile.overview.StatusExpiry
import io.github.kuucheen.bettergithub.feature.profile.overview.SubjectKind
import io.github.kuucheen.bettergithub.feature.profile.overview.dayAt
import io.github.kuucheen.bettergithub.feature.profile.overview.displayAddress
import io.github.kuucheen.bettergithub.feature.profile.overview.headline
import io.github.kuucheen.bettergithub.feature.profile.overview.lastSecondBefore
import io.github.kuucheen.bettergithub.feature.profile.overview.mentionedLogin
import io.github.kuucheen.bettergithub.feature.profile.overview.monthLabels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

class ProfileLogicTest {
    /** Thursday, January 1 to Saturday, March 14, 2026, in weeks that start on Sunday. */
    private val weeks: List<List<ContributionDay>> = (0..72)
        .map { LocalDate(2026, 1, 1).plus(it, DateTimeUnit.DAY) }
        .map { ContributionDay(it, count = if (it.month == Month.FEBRUARY) 0 else 1, level = 1) }
        .let { days -> listOf(days.take(3)) + days.drop(3).chunked(7) }

    @Test
    fun findsDaysInAnIncompleteWeek() {
        assertNull(dayAt(weeks, column = 0, row = 3))
        assertEquals(LocalDate(2026, 1, 1), dayAt(weeks, column = 0, row = 4)?.date)
        assertEquals(LocalDate(2026, 1, 4), dayAt(weeks, column = 1, row = 0)?.date)
        assertNull(dayAt(weeks, column = 99, row = 0))
    }

    @Test
    fun namesMonthsWithEnoughRoom() {
        assertEquals(listOf(MonthLabel(0, Month.JANUARY), MonthLabel(5, Month.FEBRUARY), MonthLabel(9, Month.MARCH)), monthLabels(weeks))
        assertEquals(listOf(MonthLabel(0, Month.JANUARY), MonthLabel(5, Month.FEBRUARY)), monthLabels(weeks.take(10)))
    }

    @Test
    fun asksForMonthsWithContributionsOnly() {
        val contributions = Contributions(null, 45, listOf(2026), weeks)
        assertEquals(listOf(LocalDate(2026, 3, 1), LocalDate(2026, 1, 1)), contributions.activeMonths)
        assertEquals(Instant.parse("2026-02-28T23:59:59Z"), lastSecondBefore(LocalDate(2026, 3, 1)))
    }

    @Test
    fun clearsTheStatusInTime() {
        val berlin = TimeZone.of("Europe/Berlin")
        val friday = Instant.parse("2026-12-25T10:00:00Z")
        assertNull(StatusExpiry.Never.at(friday, berlin))
        assertEquals(Instant.parse("2026-12-25T10:30:00Z"), StatusExpiry.HalfHour.at(friday, berlin))
        assertEquals(Instant.parse("2026-12-25T23:00:00Z"), StatusExpiry.Today.at(friday, berlin))
        assertEquals(Instant.parse("2026-12-27T23:00:00Z"), StatusExpiry.Week.at(friday, berlin))
    }

    @Test
    fun describesActivityLikeTheWebsite() {
        val repo = RepoId("cli", "cli")
        val subject = ActivitySubject(repo, 1, "Title", SubjectState.IssueOpen, comments = 1, at = Instant.parse("2026-12-01T00:00:00Z"))
        assertEquals("Created 1,204 commits in 1 repository", ActivityEntry.Commits(1204, 1, emptyList()).headline)
        assertEquals("Created an issue in cli/cli that received 1 comment", ActivityEntry.Popular(SubjectKind.Issue, subject).headline)
        assertEquals("Created a pull request in cli/cli", ActivityEntry.Popular(SubjectKind.Pull, subject.copy(comments = 0)).headline)
        assertEquals("Opened 1 other issue in 1 repository", ActivityEntry.Subjects(SubjectKind.Issue, 1, 1, emptyList(), afterPopular = true).headline)
        assertEquals("Reviewed 5 pull requests in 2 repositories", ActivityEntry.Subjects(SubjectKind.Review, 5, 2, emptyList()).headline)
    }

    @Test
    fun readsProfileTexts() {
        assertEquals("github", mentionedLogin("Works at @github, mostly"))
        assertNull(mentionedLogin("Linux Foundation"))
        assertEquals("example.com/me", displayAddress("https://www.example.com/me/"))
        assertEquals("example.com", displayAddress("example.com"))
    }

    @Test
    fun formatsUsage() {
        assertEquals("$1,234.50", formatDollars(1234.5))
        assertEquals("$0.0034", formatDollars(0.0034))
        assertEquals("$0.00", formatDollars(0.0))
        assertEquals("-$1.50", formatDollars(-1.5))
        val json = """{"usageItems":[{"product":"actions","sku":"actions_linux","unitType":"Minutes","grossQuantity":1250,"grossAmount":7.5,"netAmount":0}]}"""
        val item = GitHubClient.json.decodeFromString<UsageSummary>(json).usageItems.single()
        assertEquals("Actions Linux" to "1,250 minutes", item.name to item.quantity)
    }

    @Test
    fun summarizesWebhookEvents() {
        val events = listOf("push", "issues", "release", "star")
        assertEquals("All events", OrgWebhook(1, true, listOf("*")).eventSummary)
        assertEquals("push, issues, release", OrgWebhook(1, true, events.take(3)).eventSummary)
        assertEquals("push, issues and 2 other events", OrgWebhook(1, true, events).eventSummary)
    }
}
