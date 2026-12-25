package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.ui.graphics.Color
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** What was counted from [start] on. There is one number for every series of the chart. */
internal data class Interval(val start: LocalDate, val counts: List<Long>) {
    constructor(start: LocalDate, vararg counts: Long) : this(start, counts.toList())
}

internal enum class IntervalLength { Day, Week, Month }

/** How the numbers of one column of [Interval.counts] are shown. */
internal class SeriesStyle(val name: String, val color: Color)

/** GitHub's days begin at midnight UTC. In local time some of them would get the date of the day before. */
internal fun utcDate(epochSeconds: Long): LocalDate = Instant.fromEpochSeconds(epochSeconds).toLocalDateTime(TimeZone.UTC).date

/** The seven days of a week that starts at [start]. */
internal fun daysOf(start: LocalDate, counts: List<Long>): List<Interval> =
    counts.mapIndexed { day, count -> Interval(start.plus(DatePeriod(days = day)), count) }

internal fun List<Interval>.byMonth(): List<Interval> =
    groupBy { LocalDate(it.start.year, it.start.month, 1) }.map { (month, parts) ->
        Interval(month, parts.first().counts.indices.map { column -> parts.sumOf { it.counts[column] } })
    }

/** Turns every number into the sum of all numbers up to it, beginning with [before]. */
internal fun List<Interval>.accumulated(before: Long = 0): List<Interval> {
    var sum = before
    return map { interval ->
        sum += interval.counts.first()
        Interval(interval.start, sum)
    }
}

internal fun List<Interval>.toChart(length: IntervalLength, vararg styles: SeriesStyle): ChartData = ChartData(
    titles = map { it.start.title(length) },
    ticks = axisTicks(map { it.start }),
    series = styles.mapIndexed { column, style -> Series(style.name, map { it.counts[column] }, style.color) },
)

/** Weeks while they fit on a phone next to each other, months otherwise. */
internal fun List<Interval>.weeksToChart(vararg styles: SeriesStyle): ChartData =
    if (size <= MAX_WEEKS) toChart(IntervalLength.Week, *styles) else byMonth().toChart(IntervalLength.Month, *styles)

private const val MAX_WEEKS = 110

internal fun LocalDate.shortDate(): String = "${MONTHS[month.number - 1]} $day"

private fun LocalDate.title(length: IntervalLength): String = when (length) {
    IntervalLength.Day -> "${shortDate()}, $year"
    IntervalLength.Week -> "Week of ${shortDate()}, $year"
    IntervalLength.Month -> "${MONTHS[month.number - 1]} $year"
}

/** At most [limit] labels: days, months or years, depending on how much time [dates] span. */
internal fun axisTicks(dates: List<LocalDate>, limit: Int = 6): List<AxisTick> {
    if (dates.isEmpty()) return emptyList()
    val days = dates.last().toEpochDays() - dates.first().toEpochDays()
    val ticks = when {
        days < 90 -> dates.mapIndexed { index, date -> AxisTick(index, date.shortDate()) }
        days < 800 -> dates.startsOf({ it.year to it.month }) { if (it.month.number == 1) "${it.year}" else MONTHS[it.month.number - 1] }
        else -> dates.startsOf({ it.year }) { "${it.year}" }
    }
    val every = (ticks.size + limit - 1) / limit
    return ticks.filterIndexed { index, _ -> index % every == 0 }
}

/** Labels the first date of each new period. The one [LocalDate]s begin with is usually cut off, so it gets no label. */
private fun List<LocalDate>.startsOf(period: (LocalDate) -> Any, label: (LocalDate) -> String): List<AxisTick> =
    indices.drop(1).filter { period(this[it]) != period(this[it - 1]) }.map { AxisTick(it, label(this[it])) }
