package io.github.kuucheen.bettergithub.feature.insights.graphs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.IntervalLength
import io.github.kuucheen.bettergithub.feature.insights.charts.PunchCardChart
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.daysOf
import io.github.kuucheen.bettergithub.feature.insights.charts.rememberChartSelection
import io.github.kuucheen.bettergithub.feature.insights.charts.toChart
import io.github.kuucheen.bettergithub.feature.insights.charts.utcDate
import io.github.kuucheen.bettergithub.feature.insights.shared.ChartPlaceholder
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Commits per week in the last year, the days of one of these weeks, and the hours people work at. */
@Composable
internal fun CommitsPage(repo: RepoId, model: CommitsModel = koinViewModel(key = "commits:$repo") { parametersOf(repo) }) {
    ShowMessages(model)
    LoadContent(model.weeks, placeholder = { ChartPlaceholder() }) { weeks ->
        if (weeks.all { it.total == 0 }) {
            Blankslate("No commits in the last year", icon = Octicons.GitCommit24)
        } else {
            CommitCharts(weeks, model)
        }
    }
}

@Composable
private fun CommitCharts(weeks: List<CommitWeek>, model: CommitsModel) {
    val punchCard by model.punchCard.state.collectAsStateWithLifecycle()
    val commits = SeriesStyle("commits", ChartColors.commits)
    val year = remember(weeks, commits.color) {
        weeks.map { Interval(utcDate(it.week), it.total.toLong()) }.toChart(IntervalLength.Week, commits)
    }
    val selection = rememberChartSelection(year)
    val week = weeks[selection.index ?: weeks.lastIndex]
    val days = remember(week, commits.color) { daysOf(utcDate(week.week), week.days).toChart(IntervalLength.Day, commits) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp), Arrangement.spacedBy(16.dp)) {
        ChartPanel(year, ChartKind.Bars, "in the last year", selection = selection)
        Divider()
        ChartPanel(
            days,
            ChartKind.Bars,
            "per day, " + (selection.index?.let { year.titles[it].replaceFirstChar(Char::lowercase) } ?: "this week"),
            height = 140.dp,
        )
        punchCard.valueOrNull?.takeIf { card -> card.any { day -> day.any { it > 0 } } }?.let { card ->
            Divider()
            Column {
                SectionHeader("Commits by hour")
                PunchCardChart(card, ChartColors.commits, Modifier.padding(horizontal = 16.dp))
                Text(
                    "${formatNumber(card.sumOf { it.sum() })} commits, in the time zones of their authors",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                )
            }
        }
    }
}
