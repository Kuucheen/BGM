package io.github.kuucheen.bettergithub.feature.widgets

import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.feature.widgets.content.InboxThread
import io.github.kuucheen.bettergithub.feature.widgets.content.currentStreak
import io.github.kuucheen.bettergithub.feature.widgets.content.longestStreak
import io.github.kuucheen.bettergithub.feature.widgets.content.pullStatus
import io.github.kuucheen.bettergithub.feature.widgets.content.runState
import io.github.kuucheen.bettergithub.feature.widgets.content.toRow
import io.github.kuucheen.bettergithub.feature.widgets.content.weekText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class WidgetLogicTest {
    @Test
    fun keysSurviveAsText() {
        val keys = WidgetKind.entries.map { WidgetKey(it, "cli/cli".takeIf { _ -> it.needsRepository }) }
        assertEquals(keys, keys.map { WidgetKey.parse("$it") })
        assertNull(WidgetKey.parse("Runs"), "Nobody has chosen a repository yet")
        assertNull(WidgetKey.parse("Runs:../../secrets"))
        assertNull(WidgetKey.parse("FromTheFuture"))
    }

    @Test
    fun titlesLeadToPages() {
        assertEquals("https://github.com/notifications", WidgetKey(WidgetKind.Inbox).url("https://github.com"))
        assertEquals("https://github.com/cli/cli/actions", WidgetKey(WidgetKind.Runs, "cli/cli").url("https://github.com"))
        assertEquals("https://github.com/cli/cli", WidgetKey(WidgetKind.Repository, "cli/cli").url("https://github.com"))
    }

    @Test
    fun aDayThatIsNotOverDoesNotEndAStreak() {
        assertEquals(2, currentStreak(listOf(5, 0, 1, 3, 0)))
        assertEquals(3, currentStreak(listOf(5, 0, 1, 3, 2)))
        assertEquals(0, currentStreak(listOf(5, 0, 0)))
        assertEquals(0, currentStreak(emptyList()))
        assertEquals(3, longestStreak(listOf(1, 1, 1, 0, 4, 4)))
        assertEquals(0, longestStreak(emptyList()))
    }

    @Test
    fun incompleteWeeksHaveGaps() = assertEquals("--012--", weekText(mapOf(2 to 0, 3 to 1, 4 to 2)))

    @Test
    fun theMostUrgentStatusWins() {
        fun status(
            isDraft: Boolean = false, isInMergeQueue: Boolean = false, review: PullRequestReviewDecision? = null,
            mergeable: MergeableState = MergeableState.MERGEABLE, mergeState: MergeStateStatus = MergeStateStatus.BLOCKED,
            checks: StatusState? = null,
        ) = pullStatus(isDraft, isInMergeQueue, review, mergeable, mergeState, checks)?.text
        assertEquals("In merge queue", status(isInMergeQueue = true, checks = StatusState.PENDING))
        assertEquals("Changes requested", status(review = PullRequestReviewDecision.CHANGES_REQUESTED, checks = StatusState.FAILURE))
        assertEquals("Checks failing", status(isDraft = true, checks = StatusState.ERROR))
        assertEquals("Merge conflicts", status(mergeable = MergeableState.CONFLICTING))
        assertEquals("Draft", status(isDraft = true, mergeState = MergeStateStatus.CLEAN))
        assertEquals("Ready to merge", status(mergeState = MergeStateStatus.CLEAN))
        assertEquals("Review required", status(review = PullRequestReviewDecision.REVIEW_REQUIRED))
        assertNull(status())
    }

    @Test
    fun runsWithoutConclusionAreStillGoing() {
        assertEquals("In progress", runState("in_progress", null).text)
        assertEquals("Failure", runState("completed", "failure").text)
        assertEquals("Completed", runState("completed", "something_new").text)
    }

    @Test
    fun notificationsLeadToWhatTheyAreAbout() {
        fun row(type: String, url: String?, reason: String = "subscribed") = InboxThread(
            reason, Instant.fromEpochSeconds(100), InboxThread.Subject("Title", type, url), InboxThread.Repository("cli/cli"),
        ).toRow("https://github.com")

        val pull = row("PullRequest", "https://api.github.com/repos/cli/cli/pulls/12", "review_requested")
        assertEquals("https://github.com/cli/cli/pull/12", pull.url)
        assertEquals("cli/cli #12", pull.detail)
        assertEquals("Review requested", pull.status)
        assertEquals("https://github.com/cli/cli/issues/3", row("Issue", "https://api.github.com/repos/cli/cli/issues/3").url)
        assertEquals("https://github.com/cli/cli/discussions", row("Discussion", null).url)
        assertEquals("https://github.com/cli/cli/actions", row("CheckSuite", null).url)
        assertEquals("https://github.com/cli/cli", row("SomethingNew", null).url)
    }
}
