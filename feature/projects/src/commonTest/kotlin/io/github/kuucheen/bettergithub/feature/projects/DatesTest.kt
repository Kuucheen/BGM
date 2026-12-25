package io.github.kuucheen.bettergithub.feature.projects

import androidx.compose.foundation.layout.offset
import io.github.kuucheen.bettergithub.feature.projects.item.parseNumber
import io.github.kuucheen.bettergithub.feature.projects.model.Zoom
import io.github.kuucheen.bettergithub.feature.projects.model.formatDays
import io.github.kuucheen.bettergithub.feature.projects.model.formatNumber
import io.github.kuucheen.bettergithub.feature.projects.roadmap.Span
import io.github.kuucheen.bettergithub.feature.projects.roadmap.Timeline
import io.github.kuucheen.bettergithub.feature.projects.roadmap.span
import io.github.kuucheen.bettergithub.feature.projects.settings.withNextIteration
import io.github.kuucheen.bettergithub.feature.projects.shared.weeksOf
import io.github.kuucheen.bettergithub.feature.projects.view.roadmapFields
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class DatesTest {
    private val today = sampleToday

    @Test
    fun rangesShowYearsOnlyWhenNeeded() {
        assertEquals("Mar 2 - 15", formatDays(LocalDate(2026, 3, 2), LocalDate(2026, 3, 15), today))
        assertEquals("Jan 28 - Feb 10", formatDays(LocalDate(2026, 1, 28), LocalDate(2026, 2, 10), today))
        assertEquals("Dec 28, 2026 - Jan 10, 2027", formatDays(LocalDate(2026, 12, 28), LocalDate(2027, 1, 10), today))
    }

    @Test
    fun numbersHaveNoNeedlessDecimals() {
        assertEquals(listOf("3", "2.5", "0.25", "-1.05", "0"), listOf(3.0, 2.5, 0.25, -1.05, -0.001).map(::formatNumber))
        assertEquals(2.5, parseNumber(" 2,5 "))
        assertNull(parseNumber("two"))
    }

    @Test
    fun spansCoverWhatIsKnown() {
        val both = item("a", start = LocalDate(2026, 3, 1), due = LocalDate(2026, 3, 10))
        assertEquals(10, both.span(startField, dueField)?.days)
        assertEquals(1, item("b", due = LocalDate(2026, 3, 10)).span(startField, dueField)?.days)
        assertEquals(14, item("c", sprint = "s2").span(sprintField, sprintField)?.days)
        assertNull(item("d").span(startField, dueField))
        val reversed = item("e", start = LocalDate(2026, 3, 10), due = LocalDate(2026, 3, 1))
        assertEquals(LocalDate(2026, 3, 1), reversed.span(startField, dueField)?.start)
    }

    @Test
    fun timelineStartsWithAMonthAndMarksMondays() {
        val timeline = Timeline.covering(listOf(Span(LocalDate(2026, 2, 10), LocalDate(2026, 3, 1))), today, Zoom.Month)
        assertEquals(LocalDate(2026, 1, 1), timeline.start)
        assertEquals(listOf("Jan 2026", "Feb 2026", "Mar 2026", "Apr 2026"), timeline.upperTicks.map { it.text })
        assertEquals("5", timeline.lowerTicks.first().text)
        assertEquals(4, timeline.lowerTicks.first().offset)
    }

    @Test
    fun aWrongDateDoesNotMakeTheTimelineEndless() {
        val timeline = Timeline.covering(listOf(Span(LocalDate(202, 3, 1), LocalDate(20260, 3, 1))), today, Zoom.Year)
        assertEquals(2021, timeline.start.year)
        assertTrue(timeline.days < 10 * 366)
    }

    @Test
    fun roadmapsPreferFieldsNamedLikeStartAndTarget() {
        assertEquals(startField to dueField, roadmapFields(sampleFields, null, null))
        assertEquals(sprintField to sprintField, roadmapFields(listOf(sprintField, pointsField), null, null))
        assertEquals(sprintField, roadmapFields(sampleFields, "sprint", null).first)
    }

    @Test
    fun weeksStartOnMonday() {
        val weeks = weeksOf(LocalDate(2026, 3, 1))
        assertEquals(6, weeks.size)
        assertEquals(1, weeks.first().last()?.day)
        assertTrue(weeks.all { it.size == 7 })
    }

    @Test
    fun newIterationsFollowTheLastOne() {
        val next = sprintField.withNextIteration().iterations.last()
        assertEquals(LocalDate(2026, 4, 13), next.startDate)
        assertEquals("Iteration 4", next.title)
    }
}
