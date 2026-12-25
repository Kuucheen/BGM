package io.github.kuucheen.bettergithub.feature.insights.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.IntervalLength
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.toChart
import io.github.kuucheen.bettergithub.feature.insights.shared.ChartPlaceholder
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun TrafficPage(repo: RepoId, model: TrafficModel = koinViewModel(key = "traffic:$repo") { parametersOf(repo) }) {
    ShowMessages(model)
    LoadContent(model.traffic, placeholder = { ChartPlaceholder() }) { traffic ->
        val navigator = LocalNavigator.current
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            VisitorChart("Git clones", "clones", "unique cloners", traffic.clones)
            Divider()
            VisitorChart("Visitors", "views", "unique visitors", traffic.views)
            Divider()
            TableHeader("Referring sites")
            if (traffic.referrers.isEmpty()) NoData()
            traffic.referrers.forEach { site ->
                // Search engines are listed by name, everything else by address.
                val url = site.referrer.takeIf { '.' in it }?.let { "https://$it" }
                VisitorRow(site.referrer, null, site.count, site.uniques, url?.let { { navigator.openInBrowser(it) } })
            }
            Divider(Modifier.padding(top = 8.dp))
            TableHeader("Popular content")
            if (traffic.paths.isEmpty()) NoData()
            val host = navigator.webUrl(Route.Home).orEmpty().trimEnd('/')
            traffic.paths.forEach { page ->
                VisitorRow(
                    page.path.removePrefix("/$repo").ifEmpty { "Overview" }, page.title, page.count, page.uniques,
                ) { navigator.openUrl(host + page.path) }
            }
        }
    }
}

@Composable
private fun VisitorChart(title: String, count: String, uniques: String, chart: TrafficChart) {
    val all = SeriesStyle(count, ChartColors.visits)
    val people = SeriesStyle(uniques, ChartColors.visitors)
    val data = remember(chart, all.color) {
        val data = chart.days.toChart(IntervalLength.Day, all, people)
        data.copy(series = listOf(data.series[0].copy(total = chart.count), data.series[1].copy(total = chart.uniques)))
    }
    SectionHeader(title)
    ChartPanel(data, ChartKind.Areas, "in the last 14 days", Modifier.padding(bottom = 16.dp), height = 160.dp)
}

private val COLUMN = 64.dp

@Composable
private fun TableHeader(title: String) {
    SectionHeader(title) {
        Row {
            for (name in listOf("Views", "Visitors")) {
                Text(
                    name,
                    Modifier.width(COLUMN),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun VisitorRow(title: String, subtitle: String?, count: Long, uniques: Long, onClick: (() -> Unit)?) {
    ActionListItem(
        onClick = onClick,
        trailing = {
            Row(horizontalArrangement = Arrangement.End) {
                Text(formatNumber(count), Modifier.width(COLUMN), textAlign = TextAlign.End)
                Text(formatNumber(uniques), Modifier.width(COLUMN), textAlign = TextAlign.End)
            }
        },
    ) {
        Text(
            title,
            color = if (onClick != null) PrimerTheme.colors.foreground.link else PrimerTheme.colors.foreground.default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoData() {
    Text(
        "Not enough data yet",
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        color = PrimerTheme.colors.foreground.muted,
    )
}
