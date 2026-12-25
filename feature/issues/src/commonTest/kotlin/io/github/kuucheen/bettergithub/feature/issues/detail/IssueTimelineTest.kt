package io.github.kuucheen.bettergithub.feature.issues.detail

import io.github.kuucheen.bettergithub.core.conversation.TimelineEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class IssueTimelineTest {
    private fun part(ids: IntRange) =
        TimelinePart(ids.map(::event), start = ids.first, end = ids.last + 1, endCursor = "after-${ids.last}")

    private fun event(id: Int): TimelineEntry = TimelineEntry.NewChanges("$id", Instant.fromEpochSeconds(id * 60L), lastSeenOid = "")

    private fun IssueTimeline.ids() = entries.map { it.id.toInt() }

    @Test
    fun showsAGapBetweenBothEnds() {
        val timeline = IssueTimeline.of(part(0..4), part(20..24))
        val gap = timeline.lines().filterIsInstance<TimelineLine.Gap>().single()
        assertEquals(TimelineLine.Gap(hidden = 15, cursor = "after-4"), gap)
        assertEquals("after-24", timeline.endCursor)
    }

    @Test
    fun joinsEndsThatOverlap() {
        val timeline = IssueTimeline.of(part(0..4), part(2..6))
        assertEquals((0..6).toList(), timeline.ids())
        assertEquals(1, timeline.parts.size)
        assertEquals("after-6", timeline.endCursor)
    }

    @Test
    fun fillsTheGapStepByStep() {
        val start = IssueTimeline.of(part(0..4), part(20..24))
        val partly = start + part(5..9)
        assertEquals(10, partly.lines().filterIsInstance<TimelineLine.Gap>().single().hidden)
        val full = partly + part(10..21)
        assertEquals((0..24).toList(), full.ids())
        assertEquals("after-24", full.endCursor)
    }

    @Test
    fun addsNewEventsAfterOthersWereDeleted() {
        // GitHub counts one event less than before, so the new one seems to be in the list already.
        val new = TimelinePart(listOf(event(25)), start = 24, end = 25, endCursor = "after-25")
        val timeline = IssueTimeline.of(part(0..4), part(20..24)).withNew(new, after = "after-24")
        assertEquals((0..4).toList() + (20..25), timeline.ids())
        assertEquals("after-25", timeline.endCursor)
    }

    @Test
    fun showsNothingTwiceWhenPartsOverlap() {
        val shifted = TimelinePart((3..6).map(::event), start = 10, end = 14, endCursor = "after-6")
        val keys = IssueTimeline.of(part(0..4), shifted).lines().map { it.key }
        assertEquals(keys.distinct(), keys)
    }

    @Test
    fun aLinkedCommentLeavesGapsOnBothSides() {
        val timeline = IssueTimeline.of(part(0..4), part(30..34)) + part(15..19)
        assertEquals(listOf(10, 10), timeline.lines().filterIsInstance<TimelineLine.Gap>().map { it.hidden })
    }
}
