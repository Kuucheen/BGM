package io.github.kuucheen.bettergithub.feature.home

import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeStateStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergeableState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestReviewDecision
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeLogicTest {
    @Test
    fun arrangementSurvivesStoringAndUnknownEntries() {
        val arrangement = Arrangement(HomeSection.entries.reversed()).toggle(HomeSection.Recent)
        assertEquals(arrangement, Arrangement.parse(arrangement.serialize(), HomeSection.entries))
        val fromOtherVersion = Arrangement.parse("Gone,Work,-Activity", HomeSection.entries)
        assertEquals(listOf(HomeSection.Work, HomeSection.Attention, HomeSection.Favorites, HomeSection.Recent), fromOtherVersion.visible)
    }

    @Test
    fun ownPullRequestsNeedAttentionForTheMostImportantReason() {
        assertEquals(AttentionReason.ChangesRequested, reason(review = PullRequestReviewDecision.CHANGES_REQUESTED, checks = StatusState.FAILURE))
        assertEquals(AttentionReason.ChecksFailing, reason(checks = StatusState.ERROR, mergeable = MergeableState.CONFLICTING))
        assertEquals(AttentionReason.Conflicts, reason(mergeable = MergeableState.CONFLICTING))
        assertEquals(AttentionReason.ReadyToMerge, reason(mergeState = MergeStateStatus.CLEAN))
        assertEquals(null, reason(mergeState = MergeStateStatus.CLEAN, isDraft = true))
        assertEquals(null, reason(mergeState = MergeStateStatus.BLOCKED))
        assertEquals(null, reason(checks = StatusState.FAILURE, isQueued = true))
    }

    private fun reason(
        isDraft: Boolean = false,
        isQueued: Boolean = false,
        review: PullRequestReviewDecision? = null,
        mergeable: MergeableState = MergeableState.MERGEABLE,
        mergeState: MergeStateStatus = MergeStateStatus.UNKNOWN,
        checks: StatusState? = null,
    ) = attentionReason(isDraft, isQueued, review, mergeable, mergeState, checks)
}
