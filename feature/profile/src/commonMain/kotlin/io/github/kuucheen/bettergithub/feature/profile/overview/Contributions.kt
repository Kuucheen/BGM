package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.ContributionLevel
import io.github.kuucheen.bettergithub.feature.profile.graphql.ContributionsQuery
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber

@Immutable
data class ContributionDay(val date: LocalDate, val count: Int, val level: Int)

/** The contribution calendar of one [year], or of the last twelve months when that is null. Weeks start on Sunday. */
@Immutable
data class Contributions(val year: Int?, val total: Int, val years: List<Int>, val weeks: List<List<ContributionDay>>) {
    /** The first days of all months with contributions, the latest month first. */
    val activeMonths: List<LocalDate>
        get() = weeks.flatten().filter { it.count > 0 }.map { LocalDate(it.date.year, it.date.month, 1) }.distinct().sortedDescending()
}

/** The name of a month above the column of the [week] it starts in. */
data class MonthLabel(val week: Int, val month: Month)

/** Months that cover less than two columns, as the first one often does, have no room for a name. */
internal fun monthLabels(weeks: List<List<ContributionDay>>): List<MonthLabel> {
    val starts = weeks.mapIndexedNotNull { index, week ->
        val month = week.first().date.month
        MonthLabel(index, month).takeIf { index == 0 || weeks[index - 1].first().date.month != month }
    }
    return starts.filterIndexed { index, label -> (starts.getOrNull(index + 1)?.week ?: weeks.size) - label.week >= 2 }
}

/** The day at a position of the calendar, given in cells. The first week may start later than on Sunday. */
internal fun dayAt(weeks: List<List<ContributionDay>>, column: Int, row: Int): ContributionDay? =
    weeks.getOrNull(column)?.firstOrNull { it.weekday == row }

/** 0 for Sunday to 6 for Saturday. */
internal val ContributionDay.weekday: Int get() = date.dayOfWeek.isoDayNumber % 7

/** `March 4, 2026` */
internal fun LocalDate.longName(): String = "${month.fullName} $day, $year"

internal val Month.fullName: String get() = name.lowercase().replaceFirstChar(Char::uppercase)

internal fun LocalDate.startOfDay(): Instant = atStartOfDayIn(TimeZone.UTC)

/** The last second of the month or year that ends before [next]. */
internal fun lastSecondBefore(next: LocalDate): Instant = next.startOfDay() - 1.seconds

internal fun ContributionsQuery.ContributionsCollection.toContributions(year: Int?) = Contributions(
    year = year,
    total = contributionCalendar.totalContributions,
    years = contributionYears,
    weeks = contributionCalendar.weeks.map { week ->
        week.contributionDays.map { ContributionDay(LocalDate.parse(it.date), it.contributionCount, it.contributionLevel.toLevel()) }
    }.filter { it.isNotEmpty() },
)

private fun ContributionLevel.toLevel(): Int = when (this) {
    ContributionLevel.FIRST_QUARTILE -> 1
    ContributionLevel.SECOND_QUARTILE -> 2
    ContributionLevel.THIRD_QUARTILE -> 3
    ContributionLevel.FOURTH_QUARTILE -> 4
    else -> 0
}
