package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.formatDay
import io.github.kuucheen.bettergithub.feature.projects.model.monthNames
import io.github.kuucheen.bettergithub.feature.projects.model.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus

private const val DAYS_OF_WEEK = 7

/** The weeks of the month that starts with [first], from Monday to Sunday. Days of other months are null. */
internal fun weeksOf(first: LocalDate): List<List<LocalDate?>> {
    val length = first.daysUntil(first.plus(1, DateTimeUnit.MONTH))
    val days = List(first.dayOfWeek.isoDayNumber - 1) { null } + List(length) { first.plus(it, DateTimeUnit.DAY) }
    return days.chunked(DAYS_OF_WEEK).map { week -> week + List(DAYS_OF_WEEK - week.size) { null } }
}

/** Asks for a day. [onSelect] gets null when the user clears the date. */
@Composable
internal fun DateSheet(title: String, selected: LocalDate?, onSelect: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    BottomSheet(onDismiss, title) {
        CalendarMonth(selected, {
            onSelect(it)
            onDismiss()
        }, Modifier.padding(16.dp))
        if (selected != null) {
            Button(
                "Clear date",
                {
                    onSelect(null)
                    onDismiss()
                },
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun CalendarMonth(selected: LocalDate?, onSelect: (LocalDate) -> Unit, modifier: Modifier) {
    val today = remember { today() }
    var month by remember { mutableStateOf((selected ?: today).let { LocalDate(it.year, it.month, 1) }) }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(Octicons.ChevronLeft16, "Previous month", { month = month.minus(1, DateTimeUnit.MONTH) }, iconSize = 16.dp)
            Text(
                "${monthNames[month.month.number - 1]} ${month.year}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            IconButton(Octicons.ChevronRight16, "Next month", { month = month.plus(1, DateTimeUnit.MONTH) }, iconSize = 16.dp)
        }
        Row {
            listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { day ->
                Text(
                    day,
                    Modifier.weight(1f).padding(vertical = 4.dp),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
        weeksOf(month).forEach { week ->
            Row {
                week.forEach { day ->
                    Box(Modifier.weight(1f).height(44.dp), Alignment.Center) {
                        if (day != null) Day(day, day == selected, day == today) { onSelect(day) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(date: LocalDate, isSelected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Box(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 2.dp).clip(PrimerShape)
            .background(if (isSelected) colors.background.accentEmphasis else Color.Transparent)
            .border(1.dp, if (isToday) colors.border.accentEmphasis else Color.Transparent, PrimerShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = formatDay(date)
                this.selected = isSelected
            },
        Alignment.Center,
    ) { Text("${date.day}", color = if (isSelected) colors.foreground.onEmphasis else colors.foreground.default) }
}
