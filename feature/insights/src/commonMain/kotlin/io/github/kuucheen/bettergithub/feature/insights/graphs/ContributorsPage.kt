package io.github.kuucheen.bettergithub.feature.insights.graphs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.Sparkline
import io.github.kuucheen.bettergithub.feature.insights.charts.weeksToChart
import io.github.kuucheen.bettergithub.feature.insights.shared.ChartPlaceholder
import io.github.kuucheen.bettergithub.feature.insights.shared.statistics
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class ContributorsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val stats: Loader<List<ContributorStats>> = freshLoader { github.statistics(repo, "contributors") }
}

/** The people behind a repository, with a chart for everybody. GitHub only reports the first hundred of them. */
@Composable
internal fun ContributorsPage(repo: RepoId, model: ContributorsModel = koinViewModel(key = "contributors:$repo") { parametersOf(repo) }) {
    ShowMessages(model)
    LoadContent(model.stats, placeholder = { ChartPlaceholder() }) { stats ->
        if (stats.isEmpty()) Blankslate("No contributors yet", icon = Octicons.People24) else Contributors(repo, stats)
    }
}

@Composable
private fun Contributors(repo: RepoId, stats: List<ContributorStats>) {
    val navigator = LocalNavigator.current
    var period by rememberSaveable { mutableStateOf(Period.All) }
    var metric by rememberSaveable { mutableStateOf(Metric.Commits) }
    val current by produceState<Contributions?>(null, stats, period, metric) {
        value = withContext(Dispatchers.Default) { stats.contributions(period, metric) }
    }
    val shown = current ?: return ChartPlaceholder()
    val style = SeriesStyle(metric.unit, metric.color())
    val chart = remember(shown, style.color) { shown.weeks.weeksToChart(style) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 16.dp)) {
        item(key = "chart") {
            Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                    Choice(Period.entries, period, Period::title) { period = it }
                    if (remember(stats) { stats.countsLines }) Choice(Metric.entries, metric, Metric::title) { metric = it }
                }
                ChartPanel(chart, ChartKind.Areas, period.caption)
            }
            Divider()
        }
        itemsIndexed(shown.contributors, key = { _, person -> "person:${person.author.login}" }) { index, person ->
            ContributorCard(index + 1, person, shown.max, metric) { navigator.navigate(Route.Commits(repo, author = person.author.login)) }
            Divider()
        }
        if (shown.contributors.isEmpty()) {
            item(key = "empty") { Blankslate("Nobody contributed ${period.caption}", icon = Octicons.People24) }
        }
    }
}

@Composable
private fun Metric.color() = when (this) {
    Metric.Commits -> ChartColors.commits
    Metric.Additions -> ChartColors.additions
    Metric.Deletions -> ChartColors.deletions
}

@Composable
private fun <T> Choice(options: List<T>, selected: T, title: (T) -> String, onSelect: (T) -> Unit) {
    ActionMenu(options.map { option -> MenuItem(title(option), selected = option == selected) { onSelect(option) } }) { open ->
        FilterChip(title(selected), active = false, onClick = open)
    }
}

@Composable
private fun ContributorCard(rank: Int, person: Contributor, max: Long, metric: Metric, onClick: () -> Unit) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    val login = person.author.login
    Column(Modifier.clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(person.author.avatarUrl, login, size = 36.dp, onClick = { navigator.navigate(Route.User(login)) })
            Column(Modifier.weight(1f)) {
                Text(login, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val style = PrimerTheme.typography.caption
                    Text(plural(person.commits.toInt(), "commit"), style = style, color = colors.muted)
                    if (person.additions > 0 || person.deletions > 0) {
                        Text("${formatNumber(person.additions)} ++", style = style, color = colors.success)
                        Text("${formatNumber(person.deletions)} --", style = style, color = colors.danger)
                    }
                }
            }
            CounterLabel("#$rank")
        }
        Sparkline(person.values, max, metric.color())
    }
}
