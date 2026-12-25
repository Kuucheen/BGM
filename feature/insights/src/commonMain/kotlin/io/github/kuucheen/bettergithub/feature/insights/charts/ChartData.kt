package io.github.kuucheen.bettergithub.feature.insights.charts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme

/** One row of numbers in a chart. [name] follows the number when it is read out, as in `12 commits`. */
@Immutable
internal data class Series(val name: String, val values: List<Long>, val color: Color, val total: Long = values.sum())

/** A label below the chart, at the position [index]. */
@Immutable
internal data class AxisTick(val index: Int, val text: String)

/** Series that share the positions named by [titles], such as `Week of Mar 1, 2026`. */
@Immutable
internal data class ChartData(val titles: List<String>, val ticks: List<AxisTick>, val series: List<Series>) {
    val size: Int get() = titles.size
}

internal enum class ChartKind {
    Bars,

    /** Lines with a filled area, whose size only means something because the chart starts at zero. */
    Areas,

    /** Lines in a chart that starts near the smallest value, for things that change little compared to their size. */
    Lines,
}

/** Remembers which position of a chart was touched. */
@Stable
internal class ChartSelection {
    var index: Int? by mutableStateOf(null)
}

@Composable
internal fun rememberChartSelection(data: ChartData): ChartSelection = remember(data.titles) { ChartSelection() }

/** The colors of what the charts show. The same thing has the same color in all of them. */
internal object ChartColors {
    val commits: Color @Composable get() = PrimerTheme.colors.display.blueFg
    val stars: Color @Composable get() = PrimerTheme.colors.display.yellowFg
    val visits: Color @Composable get() = PrimerTheme.colors.display.greenFg
    val visitors: Color @Composable get() = PrimerTheme.colors.display.blueFg

    // Additions are drawn above and deletions below the baseline, so nobody has to tell the two colors apart.
    val additions: Color @Composable get() = PrimerTheme.colors.foreground.success
    val deletions: Color @Composable get() = PrimerTheme.colors.foreground.danger
}
