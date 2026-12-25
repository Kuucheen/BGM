package io.github.kuucheen.bettergithub.feature.projects.roadmap

import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.Zoom
import io.github.kuucheen.bettergithub.feature.projects.model.monthNames
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** The days from [start] to [end], both included. */
internal data class Span(val start: LocalDate, val end: LocalDate) {
    val days: Int get() = start.daysUntil(end) + 1
}

/** When this item takes place. With only one of the two fields filled it lasts a day, or a whole iteration. */
internal fun ProjectItem.span(startField: ProjectField?, targetField: ProjectField?): Span? {
    val start = startField?.let { it.daysOf(valueOf(it)) }
    val target = targetField?.let { it.daysOf(valueOf(it)) }
    val from = start?.start ?: target?.start ?: return null
    val to = target?.end ?: start?.end ?: return null
    return if (from <= to) Span(from, to) else Span(to, from)
}

private fun ProjectField.daysOf(value: FieldValue?): Span? = when (value) {
    is FieldValue.Date -> Span(value.date, value.date)
    is FieldValue.InIteration -> iteration(value.id)?.let { Span(it.startDate, it.endDate) }
    else -> null
}

/** A label above the timeline, [offset] days after its start. */
internal data class Tick(val offset: Int, val text: String)

/** The part of the calendar a roadmap covers. */
internal class Timeline(val start: LocalDate, end: LocalDate, private val zoom: Zoom) {
    val days = start.daysUntil(end)

    fun offsetOf(date: LocalDate): Int = start.daysUntil(date)

    /** The part of [span] that is on this timeline. Bars that go on for centuries can't be laid out. */
    fun limit(span: Span): Span {
        val last = start.plus(days - 1, DateTimeUnit.DAY)
        return Span(span.start.coerceIn(start, last), span.end.coerceIn(start, last))
    }

    private val months = generateSequence(start) { it.plus(1, DateTimeUnit.MONTH) }.takeWhile { it < end }.toList()

    val upperTicks: List<Tick> = when (zoom) {
        Zoom.Year -> months.filter { it.month.number == 1 || it == start }.map { Tick(offsetOf(it), "${it.year}") }
        else -> months.map { Tick(offsetOf(it), "${monthNames[it.month.number - 1]} ${it.year}") }
    }

    val lowerTicks: List<Tick> = when (zoom) {
        Zoom.Year -> months.map { Tick(offsetOf(it), monthNames[it.month.number - 1]) }
        else -> generateSequence(start.plus((DAYS_OF_WEEK + 1 - start.dayOfWeek.isoDayNumber) % DAYS_OF_WEEK, DateTimeUnit.DAY)) {
            it.plus(DAYS_OF_WEEK, DateTimeUnit.DAY)
        }.takeWhile { it < end }.map { Tick(offsetOf(it), "${it.day}") }.toList()
    }

    companion object {
        private const val DAYS_OF_WEEK = 7
        private const val MAX_YEARS = 4

        /** Covers all [spans] and today, with room on both sides. A date with a typo doesn't make it endless. */
        fun covering(spans: List<Span>, today: LocalDate, zoom: Zoom): Timeline {
            val margin = when (zoom) {
                Zoom.Month -> 1
                Zoom.Quarter -> 3
                Zoom.Year -> 6
            }
            val first = (spans.map { it.start } + today).min().coerceAtLeast(today.minus(MAX_YEARS, DateTimeUnit.YEAR))
            val last = (spans.map { it.end } + today).max().coerceAtMost(today.plus(MAX_YEARS, DateTimeUnit.YEAR))
            val start = first.minus(margin, DateTimeUnit.MONTH)
            val end = last.plus(margin + 1, DateTimeUnit.MONTH)
            return Timeline(LocalDate(start.year, start.month, 1), LocalDate(end.year, end.month, 1), zoom)
        }
    }
}
