package io.github.kuucheen.bettergithub.widgets.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.Text
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContributions
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import kotlin.math.roundToInt

private const val DAYS = 7
private const val GAP = 0.2f

/** The green squares. The latest weeks are always there, earlier ones as far as there is room. */
@Composable
internal fun ContributionsView(contributions: WidgetContributions, url: String) {
    val size = LocalSize.current
    val theme = LocalWidgetTheme.current
    val density = LocalContext.current.resources.displayMetrics.density
    val distance = minOf((size.height - HEADER_HEIGHT - 30.dp) / DAYS, 28.dp)
    val weeks = contributions.weeks.takeLast(((size.width - 28.dp) / distance).toInt().coerceAtLeast(1))
    val summary = "${plural(contributions.total, "contribution")} in the last year"
    Column(GlanceModifier.fillMaxSize().padding(horizontal = 14.dp).clickable(open(url))) {
        Box(
            GlanceModifier.fillMaxWidth().height(distance * DAYS).semantics { contentDescription = summary },
            contentAlignment = Alignment.Center,
        ) {
            // One picture for each color, because Android can only change colors with the mode of the system by tinting a picture.
            theme.contributions.forEachIndexed { level, color ->
                Image(
                    ImageProvider(squares(weeks, level, (distance.value * density).roundToInt().coerceAtLeast(2))),
                    null,
                    GlanceModifier.size(distance * weeks.size, distance * DAYS),
                    colorFilter = ColorFilter.tint(color),
                )
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        val text = if (size.width >= 220.dp) summary else "${formatNumber(contributions.total)} in the last year"
        Text(text, style = theme.detail, maxLines = 1)
    }
}

/** Marks the days with this [level]. A picture that only consists of transparency is a quarter of the size of others. */
private fun squares(weeks: List<String>, level: Int, distance: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(distance * weeks.size, distance * DAYS, Bitmap.Config.ALPHA_8)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val side = distance * (1 - GAP)
    weeks.forEachIndexed { column, days ->
        days.forEachIndexed { row, day ->
            if (day.digitToIntOrNull() == level) {
                val left = column * distance.toFloat()
                val top = row * distance.toFloat()
                canvas.drawRoundRect(left, top, left + side, top + side, side / 5, side / 5, paint)
            }
        }
    }
    return bitmap
}

@Composable
internal fun StreakView(contributions: WidgetContributions, url: String) {
    val theme = LocalWidgetTheme.current
    val tone = if (contributions.today > 0) WidgetTone.Attention else WidgetTone.Muted
    Row(
        GlanceModifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp).clickable(open(url)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(WidgetIcon.Flame, tone, size = 28)
                Spacer(GlanceModifier.width(6.dp))
                Text(formatNumber(contributions.streak), style = theme.bigNumber, maxLines = 1)
            }
            Text(if (contributions.streak == 1) "day in a row" else "days in a row", style = theme.body, maxLines = 1)
            val today = if (contributions.today > 0) "${formatNumber(contributions.today)} today" else "Nothing yet today"
            Text(today, style = theme.detail, maxLines = 1)
        }
        if (LocalSize.current.width >= 250.dp) {
            Fact(formatNumber(contributions.longestStreak), "longest streak", 90.dp)
            Fact(formatNumber(contributions.total), "in the last year", 90.dp)
        }
    }
}

@Composable
private fun Fact(value: String, label: String, width: Dp) {
    Column(GlanceModifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = LocalWidgetTheme.current.number, maxLines = 1)
        Text(label, style = LocalWidgetTheme.current.detail, maxLines = 1)
    }
}
