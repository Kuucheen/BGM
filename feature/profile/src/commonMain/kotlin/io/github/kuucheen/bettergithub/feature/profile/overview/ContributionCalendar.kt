package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import kotlin.math.floor

@Composable
internal fun ContributionSection(state: LoadState<Contributions>, model: ProfileModel) {
    val year by model.year.collectAsStateWithLifecycle()
    val contributions = state.valueOrNull
    Column(Modifier.padding(top = 8.dp)) {
        SectionHeader("Contributions") {
            val years = contributions?.years.orEmpty()
            val choices = listOf(MenuItem("Last 12 months", selected = year == null) { model.showYear(null) }) +
                years.map { MenuItem("$it", selected = year == it) { model.showYear(it) } }
            if (years.isNotEmpty()) ActionMenu(choices) { open -> FilterChip(year?.toString() ?: "Last 12 months", year != null, open) }
        }
        when {
            state is LoadState.Failed -> ErrorState(state.error, model.contributions::refresh)
            contributions == null -> SkeletonBox(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(150.dp), PrimerShape)
            else -> ContributionCalendar(contributions)
        }
    }
}

private val cellSize = 12.dp
private val cellDistance = 15.dp
private val monthRowHeight = 18.dp

/** The green squares. The latest weeks are visible first, and touching a day tells its number of contributions. */
@Composable
internal fun ContributionCalendar(contributions: Contributions, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    val caption = PrimerTheme.typography.caption.copy(color = colors.foreground.muted, fontSize = 11.sp)
    val measurer = rememberTextMeasurer()
    var chosen by remember(contributions) { mutableStateOf<ContributionDay?>(null) }
    val weeks = contributions.weeks
    val labels = remember(contributions) { monthLabels(weeks) }
    val period = contributions.year?.let { "in $it" } ?: "in the last year"
    val total = "${plural(contributions.total, "contribution")} $period"
    val levels = colors.contribution.run { listOf(level0, level1, level2, level3, level4) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(Int.MAX_VALUE)).padding(horizontal = 16.dp)) {
            Canvas(
                Modifier.size(cellDistance * weeks.size, monthRowHeight + cellDistance * 7)
                    .semantics { contentDescription = total }
                    .pointerInput(contributions) {
                        detectTapGestures { position ->
                            val column = (position.x / cellDistance.toPx()).toInt()
                            val row = floor((position.y - monthRowHeight.toPx()) / cellDistance.toPx()).toInt()
                            chosen = dayAt(weeks, column, row).takeIf { it != chosen }
                        }
                    },
            ) {
                val distance = cellDistance.toPx()
                labels.forEach { drawText(measurer.measure(it.month.fullName.take(3), caption), topLeft = Offset(it.week * distance, 0f)) }
                val radius = CornerRadius(2.5.dp.toPx())
                val square = Size(cellSize.toPx(), cellSize.toPx())
                weeks.forEachIndexed { column, week ->
                    week.forEach { day ->
                        val corner = Offset(column * distance, monthRowHeight.toPx() + day.weekday * distance)
                        drawRoundRect(levels[day.level], corner, square, radius)
                        val isChosen = day == chosen
                        val outline = if (isChosen) colors.foreground.accent else colors.foreground.default.copy(alpha = 0.06f)
                        drawRoundRect(outline, corner, square, radius, Stroke(if (isChosen) 2.dp.toPx() else 1.dp.toPx()))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            val day = chosen
            Text(
                if (day == null) total else "${if (day.count == 0) "No contributions" else plural(day.count, "contribution")} on ${day.date.longName()}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Less", Modifier.padding(end = 2.dp), style = caption)
                levels.forEach { Box(Modifier.size(10.dp).background(it, RoundedCornerShape(2.dp))) }
                Text("More", Modifier.padding(start = 2.dp), style = caption)
            }
        }
    }
}
