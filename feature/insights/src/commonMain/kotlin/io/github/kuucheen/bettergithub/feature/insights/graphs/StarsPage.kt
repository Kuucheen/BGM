package io.github.kuucheen.bettergithub.feature.insights.graphs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.IntervalLength
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.accumulated
import io.github.kuucheen.bettergithub.feature.insights.charts.toChart
import io.github.kuucheen.bettergithub.feature.insights.charts.weeksToChart
import io.github.kuucheen.bettergithub.feature.insights.shared.ChartPlaceholder
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

private val RANGES = listOf("30 days", "1 year", "All time")

/** How the number of stars grew, and when most of them were given. */
@Composable
internal fun StarsPage(repo: RepoId, model: StarsModel = koinViewModel(key = "stars:$repo") { parametersOf(repo) }) {
    var range by rememberSaveable { mutableIntStateOf(1) }
    ShowMessages(model)
    Column {
        SegmentedControl(RANGES, range, { range = it }, Modifier.padding(16.dp))
        LoadContent(if (range == 2) model.allTime else model.lastYear, placeholder = { ChartPlaceholder() }) { history ->
            if (history.total == 0L) Blankslate("No stars yet", icon = Octicons.Star24) else StarCharts(repo, history, range)
        }
    }
}

@Composable
private fun StarCharts(repo: RepoId, history: StarHistory, range: Int) {
    val navigator = LocalNavigator.current
    val total = SeriesStyle("stars", ChartColors.stars)
    val new = SeriesStyle("new stars", ChartColors.stars)
    val (growth, gained) = remember(history, range, total.color) {
        if (range == 0) {
            val days = history.lastDays(30, today = Clock.System.now().epochSeconds / 1.days.inWholeSeconds)
            val before = history.total - days.sumOf { it.counts.first() }
            days.accumulated(before).toChart(IntervalLength.Day, total) to days.toChart(IntervalLength.Day, new)
        } else {
            val weeks = history.byWeek()
            weeks.accumulated(history.before).toChart(IntervalLength.Week, total) to weeks.weeksToChart(new)
        }
    }
    // The sum of a growing total means nothing; what counts is where it ended.
    val current = remember(growth) { growth.copy(series = growth.series.map { it.copy(total = history.total) }) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(20.dp)) {
        ChartPanel(current, if (range == 2) ChartKind.Areas else ChartKind.Lines, "today")
        Divider()
        ChartPanel(
            gained, ChartKind.Bars, listOf("in the last 30 days", "in the last year", "since the first star")[range], height = 140.dp,
        )
        Column {
            Divider()
            NavigationRow("Stargazers", Octicons.Star16, { navigator.navigate(Route.Stargazers(repo)) })
        }
    }
}
