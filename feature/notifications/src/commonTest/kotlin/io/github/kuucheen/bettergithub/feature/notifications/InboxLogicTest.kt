package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.notifications.inbox.Grouping
import io.github.kuucheen.bettergithub.feature.notifications.inbox.InboxQuery
import io.github.kuucheen.bettergithub.feature.notifications.inbox.InboxView
import io.github.kuucheen.bettergithub.feature.notifications.inbox.groupedBy
import io.github.kuucheen.bettergithub.feature.notifications.inbox.mergeNewest
import io.github.kuucheen.bettergithub.feature.notifications.inbox.otherTerms
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZone

class InboxLogicTest {
    private fun String.matches(thread: NotificationThread) = InboxQuery.parse(this).matches(thread)

    @Test
    fun valuesOfOneQualifierAreAlternativesAndQualifiersAddUp() {
        val pull = thread("1", type = SubjectType.PullRequest, reason = Reason.ReviewRequested, repo = "cli/cli")
        assertTrue("reason:mention reason:review-requested".matches(pull))
        assertFalse("reason:mention repo:cli/cli".matches(pull))
        assertTrue("is:unread is:pr org:CLI".matches(pull))
        assertFalse("is:unread is:issue".matches(pull))
        assertFalse("is:pr is:unread".matches(pull.copy(unread = false)))
        assertFalse("-repo:cli/cli".matches(pull))
        assertTrue("reason:participating".matches(pull))
        assertFalse("reason:participating".matches(pull.copy(reasonName = "subscribed")))
    }

    @Test
    fun wordsSearchTitlesAndQuotesKeepThemTogether() {
        val issue = thread("12", title = "Crash on startup")
        assertTrue("crash startup".matches(issue))
        assertFalse("\"crash startup\"".matches(issue))
        assertTrue("\"Crash on\" #12".matches(issue))
        assertTrue("reason:".matches(issue), "A qualifier without a value is still being typed")
    }

    @Test
    fun filterLabelOnlyIncludesTermsWithoutAChip() {
        assertNull(InboxQuery.parse("repo:cli/cli is:pr reason:mention is:saved").otherTerms())
        assertEquals("fix -repo:cli/cli", InboxQuery.parse("fix -repo:cli/cli is:done").otherTerms())
        assertEquals("is:read org:cli", InboxQuery.parse("is:read org:cli is:issue").otherTerms())
    }

    @Test
    fun queriesSurviveBeingWrittenAndRead() {
        val text = "repo:cli/cli -reason:ci-activity \"two words\" foo:bar"
        assertEquals(text, InboxQuery.parse(text).toString())
        assertEquals("reason:team-mention", InboxQuery.parse("Reason:TEAM_MENTION").toString())
        assertEquals(InboxView.Done, InboxQuery.parse("is:done").view)
    }

    @Test
    fun choosingTypesKeepsTheRestOfTheQuery() {
        val query = InboxQuery.parse("is:unread is:issue repo:a/b")
        assertEquals("is:unread repo:a/b is:pr", query.with("is", listOf("pr"), among = SubjectType.allQueryNames).toString())
        assertEquals("is:unread is:issue", query.with("repo", emptyList()).toString())
    }

    @Test
    fun groupsByDayAndRepository() {
        val threads = listOf(thread("1"), thread("2", repo = "a/b", hoursAgo = 13), thread("3", hoursAgo = 24 * 40))
        assertEquals(listOf("Today", "Yesterday", "Older"), threads.groupedBy(Grouping.Date, noon, TimeZone.UTC).map { it.title })
        assertEquals(
            listOf("cli/cli" to listOf("1", "3"), "a/b" to listOf("2")),
            threads.groupedBy(Grouping.Repository, noon).map { group -> group.title to group.threads.map { it.id } },
        )
    }

    @Test
    fun newestPageReplacesOnlyWhatItCovers() {
        val loaded = listOf(thread("1", hoursAgo = 1), thread("2", hoursAgo = 2), thread("3", hoursAgo = 3), thread("4", hoursAgo = 4))
        // 2 was read elsewhere, 4 has news.
        val newest = listOf(thread("4"), thread("1", hoursAgo = 1), thread("3", hoursAgo = 3))
        assertEquals(listOf("4", "1", "3"), mergeNewest(loaded, newest, isComplete = false).map { it.id })
        assertEquals(listOf("1", "2", "3", "4"), mergeNewest(loaded, newest.drop(1).take(1), isComplete = false).map { it.id })
        assertEquals(emptyList(), mergeNewest(loaded, emptyList(), isComplete = true))
    }

    @Test
    fun opensTheLatestComment() {
        val repo = RepoId("cli", "cli")
        val comment = "https://api.github.com/repos/cli/cli/issues/comments/99"
        assertEquals(Route.Issue(repo, 5, 99), thread("5", latestCommentUrl = comment).route())
        val pull = "https://api.github.com/repos/cli/cli/pulls/5"
        assertEquals(Route.Pull(repo, 5), thread("5", type = SubjectType.PullRequest, url = pull, latestCommentUrl = pull).route())
        val reviewComment = "https://api.github.com/repos/cli/cli/pulls/comments/99"
        assertEquals(Route.Pull(repo, 5), thread("5", type = SubjectType.PullRequest, url = pull, latestCommentUrl = reviewComment).route())
        assertNull(thread("5", type = SubjectType.CheckSuite, url = null).route())
        assertEquals(Route.Invitations, thread("5", type = SubjectType.Invitation, url = null).route())
    }

    @Test
    fun readsWorkflowTitles() {
        assertEquals(WorkflowTitle("CI", "failure", "main"), WorkflowTitle.parse("CI workflow run failed for main branch"))
        assertEquals(WorkflowTitle("Build it", "cancelled", "fix/a b"), WorkflowTitle.parse("Build it workflow run, Attempt #2 cancelled for fix/a b branch"))
        assertNull(WorkflowTitle.parse("Something else"))
    }
}
