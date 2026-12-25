package io.github.kuucheen.bettergithub.feature.issues.milestones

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
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn

/** `March 5, 2026`. */
internal fun formatDay(date: LocalDate): String = "${date.month.title} ${date.day}, ${date.year}"

private val Enum<*>.title: String get() = name.lowercase().replaceFirstChar { it.uppercase() }

/** The weeks of the month that starts with [first], from Monday to Sunday. Days of other months are null. */
internal fun weeksOf(first: LocalDate): List<List<LocalDate?>> {
    val length = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
    val days = List(first.dayOfWeek.isoDayNumber - 1) { null } + List(length) { first.plus(it, DateTimeUnit.DAY) }
    return days.chunked(7).map { week -> week + List(7 - week.size) { null } }
}

/** One month of a calendar with arrows to the ones before and after it. */
@Composable
internal fun CalendarMonth(selected: LocalDate?, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
    var month by remember { mutableStateOf((selected ?: today).let { LocalDate(it.year, it.month, 1) }) }
    BorderBox(modifier) {
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Octicons.ChevronLeft16, "Previous month", { month = month.minus(1, DateTimeUnit.MONTH) }, iconSize = 16.dp)
            Text(
                "${month.month.title} ${month.year}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            IconButton(Octicons.ChevronRight16, "Next month", { month = month.plus(1, DateTimeUnit.MONTH) }, iconSize = 16.dp)
        }
        Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            Row {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        day.title.take(2),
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
                selected = isSelected
            },
        Alignment.Center,
    ) { Text("${date.day}", color = if (isSelected) colors.foreground.onEmphasis else colors.foreground.default) }
}
