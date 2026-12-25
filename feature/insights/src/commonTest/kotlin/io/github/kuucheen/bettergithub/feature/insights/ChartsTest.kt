package io.github.kuucheen.bettergithub.feature.insights

import io.github.kuucheen.bettergithub.feature.insights.charts.AxisTick
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartAxis
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartScale
import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.accumulated
import io.github.kuucheen.bettergithub.feature.insights.charts.axisTicks
import io.github.kuucheen.bettergithub.feature.insights.charts.byMonth
import io.github.kuucheen.bettergithub.feature.insights.charts.peak
import io.github.kuucheen.bettergithub.feature.insights.charts.utcDate
import io.github.kuucheen.bettergithub.feature.insights.graphs.StarHistory
import io.github.kuucheen.bettergithub.feature.insights.graphs.StarWeek
import io.github.kuucheen.bettergithub.feature.insights.graphs.toPunchCard
import io.github.kuucheen.bettergithub.feature.insights.project.TrafficDay
import io.github.kuucheen.bettergithub.feature.insights.project.fillDays
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class ChartsTest {
    private fun weeks(start: LocalDate, count: Int) = List(count) { start.plus(DatePeriod(days = 7 * it)) }

    @Test
    fun scaleEndsAtRoundNumbers() {
        assertEquals(listOf(0L, 50L, 100L, 150L), ChartScale.of(listOf(3, 114)).lines)
        assertEquals(listOf(0L, 1L), ChartScale.of(listOf(0, 0)).lines)
        assertEquals(listOf(0L, 1L, 2L), ChartScale.of(listOf(2)).lines)
    }

    @Test
    fun scaleContainsNegativeNumbers() {
        val scale = ChartScale.of(listOf(900, -350))
        assertEquals(-500, scale.min)
        assertEquals(1000, scale.max)
        assertEquals(1f / 3, scale.fractionOf(0), 0.001f)
    }

    @Test
    fun scaleOfSlowGrowthStartsNearTheData() {
        val scale = ChartScale.of(listOf(41_129, 47_778), containsZero = false)
        assertEquals(listOf(40_000L, 42_000L, 44_000L, 46_000L, 48_000L), scale.lines)
        assertEquals(listOf(5L, 6L), ChartScale.of(listOf(5, 5), containsZero = false).lines)
    }

    @Test
    fun fingerFindsTheNearestPosition() {
        val bars = ChartAxis(100f, 200f, 10, inSlots = true)
        assertEquals(0, bars.indexAt(20f))
        assertEquals(1, bars.indexAt(110f))
        assertEquals(9, bars.indexAt(999f))
        val line = ChartAxis(100f, 200f, 11, inSlots = false)
        assertEquals(1, line.indexAt(114f))
        assertEquals(2, line.indexAt(116f))
        assertEquals(0, ChartAxis(100f, 200f, 1, inSlots = false).indexAt(150f))
    }

    @Test
    fun ticksFollowTheLengthOfTheTime() {
        val days = List(30) { LocalDate(2026, 3, 1).plus(DatePeriod(days = it)) }
        assertEquals(AxisTick(0, "Mar 1"), axisTicks(days).first())
        assertTrue(axisTicks(days).size <= 6)
        val year = axisTicks(weeks(LocalDate(2025, 12, 7), 52))
        assertEquals(listOf("2026", "Mar", "May", "Jul", "Sep", "Nov"), year.map { it.text })
        assertEquals(listOf("2022", "2024", "2026"), axisTicks(weeks(LocalDate(2021, 5, 2), 290), limit = 3).map { it.text })
        assertEquals(emptyList(), axisTicks(emptyList()))
    }

    @Test
    fun weeksAddUpToMonths() {
        val weeks = weeks(LocalDate(2026, 1, 18), 4).map { Interval(it, 2, -1) }
        assertEquals(listOf(Interval(LocalDate(2026, 1, 1), 4, -2), Interval(LocalDate(2026, 2, 1), 4, -2)), weeks.byMonth())
    }

    @Test
    fun growthStartsWithWhatWasThereBefore() {
        val start = LocalDate(2026, 1, 4)
        assertEquals(listOf(12L, 15L), listOf(Interval(start, 2), Interval(start, 3)).accumulated(10).map { it.counts.single() })
    }

    @Test
    fun starsOfTheLastDaysLeaveOutTheFuture() {
        val sunday = 1797724800L
        val history = StarHistory(
            100, listOf(StarWeek(sunday - 604_800, 7, List(7) { 1 }), StarWeek(sunday, 5, listOf(3, 2, 0, 0, 0, 0, 0))),
        )
        val today = utcDate(sunday).plus(DatePeriod(days = 1))
        val days = history.lastDays(4, today.toEpochDays())
        assertEquals(today, days.last().start)
        assertEquals(listOf(1L, 1L, 3L, 2L), days.map { it.counts.single() })
        assertEquals(88, history.before)
    }

    @Test
    fun trafficHasNoGaps() {
        val days = listOf(TrafficDay(Instant.parse("2026-03-10T00:00:00Z"), 5, 2)).fillDays(LocalDate(2026, 3, 14))
        assertEquals(14, days.size)
        assertEquals(LocalDate(2026, 3, 1), days.first().start)
        assertEquals(Interval(LocalDate(2026, 3, 10), 5, 2), days[9])
        assertEquals(7, days.sumOf { it.counts.sum() })
    }

    @Test
    fun punchCardFindsTheBusiestHour() {
        val card = listOf(listOf(0L, 5L, 3L), listOf(2L, 14L, 179L)).toPunchCard()
        assertEquals(2 to 14, card.peak())
        assertEquals(3, card[0][5])
    }
}
