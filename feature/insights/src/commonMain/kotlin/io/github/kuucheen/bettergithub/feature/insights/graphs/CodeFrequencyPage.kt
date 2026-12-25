package io.github.kuucheen.bettergithub.feature.insights.graphs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.weeksToChart
import io.github.kuucheen.bettergithub.feature.insights.shared.ChartPlaceholder
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val WEEKS_PER_YEAR = 52

/** Lines added and deleted per week over the whole history. */
@Composable
internal fun CodeFrequencyPage(repo: RepoId, model: CommitsModel = koinViewModel(key = "commits:$repo") { parametersOf(repo) }) {
    val state by model.codeFrequency.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    if ((state as? LoadState.Failed)?.error is GitHubException.Validation) {
        Blankslate(
            "Too many commits",
            description = "GitHub only counts lines in repositories with fewer than 10,000 commits.",
            icon = Octicons.Diff24,
        )
    } else {
        LoadContent(model.codeFrequency, placeholder = { ChartPlaceholder() }) { weeks ->
            if (weeks.isEmpty()) Blankslate("No commits yet", icon = Octicons.Diff24) else CodeFrequencyChart(weeks)
        }
    }
}

@Composable
private fun CodeFrequencyChart(weeks: List<Interval>) {
    var showsAll by rememberSaveable { mutableStateOf(false) }
    val additions = SeriesStyle("additions", ChartColors.additions)
    val deletions = SeriesStyle("deletions", ChartColors.deletions)
    val data = remember(weeks, showsAll, additions.color) {
        (if (showsAll) weeks else weeks.takeLast(WEEKS_PER_YEAR)).weeksToChart(additions, deletions)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp), Arrangement.spacedBy(20.dp)) {
        SegmentedControl(
            listOf("Last year", "All time"), if (showsAll) 1 else 0, { showsAll = it == 1 }, Modifier.padding(horizontal = 16.dp),
        )
        ChartPanel(data, ChartKind.Bars, if (showsAll) "since the first commit" else "in the last year", height = 280.dp)
    }
}
