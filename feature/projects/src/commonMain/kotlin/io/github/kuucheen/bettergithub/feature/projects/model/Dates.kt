package io.github.kuucheen.bettergithub.feature.projects.model

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

fun Instant.toLocalDay(): LocalDate = toLocalDateTime(TimeZone.currentSystemDefault()).date

/** `Jan 4, 2026`. */
fun formatDay(date: LocalDate, withYear: Boolean = true): String =
    "${monthNames[date.month.number - 1]} ${date.day}" + if (withYear) ", ${date.year}" else ""

/** `Jan 4 - 17` or `Jan 28 - Feb 10`, with years only where they differ from [today]. */
fun formatDays(start: LocalDate, end: LocalDate, today: LocalDate = today()): String {
    val withYear = start.year != today.year || end.year != today.year
    val last = if (start.month == end.month && start.year == end.year) {
        "${end.day}" + if (withYear) ", ${end.year}" else ""
    } else {
        formatDay(end, withYear)
    }
    return formatDay(start, withYear && start.year != end.year) + " - " + last
}

/** Up to two decimals and none that aren't needed: `3`, `2.5`, `0.25`. */
fun formatNumber(number: Double): String {
    val hundredths = (abs(number) * 100).roundToLong()
    val sign = if (number < 0 && hundredths != 0L) "-" else ""
    val decimals = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
    return sign + hundredths / 100 + if (decimals.isEmpty()) "" else ".$decimals"
}
