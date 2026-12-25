package io.github.kuucheen.bettergithub.feature.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartKind
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartPanel
import io.github.kuucheen.bettergithub.feature.insights.charts.Interval
import io.github.kuucheen.bettergithub.feature.insights.charts.IntervalLength
import io.github.kuucheen.bettergithub.feature.insights.charts.SeriesStyle
import io.github.kuucheen.bettergithub.feature.insights.charts.toChart
import io.github.kuucheen.bettergithub.feature.insights.graphs.CodeFrequencyPage
import io.github.kuucheen.bettergithub.feature.insights.graphs.CommitsPage
import io.github.kuucheen.bettergithub.feature.insights.graphs.ContributorsPage
import io.github.kuucheen.bettergithub.feature.insights.graphs.StarsPage
import io.github.kuucheen.bettergithub.feature.insights.project.CommunityPage
import io.github.kuucheen.bettergithub.feature.insights.project.DependenciesPage
import io.github.kuucheen.bettergithub.feature.insights.project.TrafficPage
import io.github.kuucheen.bettergithub.feature.insights.pulse.PulsePage
import io.github.kuucheen.bettergithub.feature.insights.shared.PageHost
import io.github.kuucheen.bettergithub.feature.insights.shared.RepoPage
import io.github.kuucheen.bettergithub.feature.insights.shared.rememberPageStack
import io.github.kuucheen.bettergithub.feature.insights.shared.statistics
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Clock

/** The pages of the Insights tab, in the order of github.com. */
internal enum class InsightsTopic(val title: String, val description: String, val icon: ImageVector, val webPath: String) {
    Pulse("Pulse", "What happened lately", Octicons.Pulse16, "pulse"),
    Contributors("Contributors", "Who worked on it, and when", Octicons.People16, "graphs/contributors"),
    Community("Community standards", "Files that help others to contribute", Octicons.Checklist16, "community"),
    Commits("Commits", "Commits per week, day and hour", Octicons.GitCommit16, "graphs/commit-activity"),
    CodeFrequency("Code frequency", "Lines added and deleted per week", Octicons.Diff16, "graphs/code-frequency"),
    Stars("Star history", "How the number of stars grew", Octicons.Star16, "stargazers"),
    Dependencies("Dependency graph", "Packages, versions and licenses", Octicons.Package16, "network/dependencies"),
    Traffic("Traffic", "Visitors, clones and where they come from", Octicons.Graph16, "graphs/traffic"),
}

/** Without a [topic] it is the overview of all of them. */
@Serializable
private data class InsightsPage(val topic: InsightsTopic? = null)

@Serializable
internal data class Participation(val all: List<Long> = emptyList())

/** The numbers cover the 52 weeks up to and including today, oldest first. */
internal fun Participation.toWeeks(today: LocalDate): List<Interval> =
    all.mapIndexed { index, commits -> Interval(today.minus(DatePeriod(days = 7 * (all.size - index) - 1)), commits) }

internal class InsightsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val participation: Loader<Participation> = freshLoader { github.statistics(repo, "participation") }
}

@Composable
internal fun InsightsScreen(repo: RepoId, topic: String?) {
    val stack = rememberPageStack(InsightsPage(), InsightsPage(InsightsTopic.entries.find { it.webPath == topic }))
    PageHost(stack) { (topic) ->
        if (topic == null) {
            InsightsOverview(repo, { stack.open(InsightsPage(it)) })
        } else {
            RepoPage(repo, topic.title, topic.webPath, stack::back) {
                when (topic) {
                    InsightsTopic.Pulse -> PulsePage(repo)
                    InsightsTopic.Contributors -> ContributorsPage(repo)
                    InsightsTopic.Community -> CommunityPage(repo)
                    InsightsTopic.Commits -> CommitsPage(repo)
                    InsightsTopic.CodeFrequency -> CodeFrequencyPage(repo)
                    InsightsTopic.Stars -> StarsPage(repo)
                    InsightsTopic.Dependencies -> DependenciesPage(repo)
                    InsightsTopic.Traffic -> TrafficPage(repo)
                }
            }
        }
    }
}

@Composable
private fun InsightsOverview(
    repo: RepoId,
    onOpen: (InsightsTopic) -> Unit,
    model: InsightsModel = koinViewModel(key = "insights:$repo") { parametersOf(repo) },
) {
    val navigator = LocalNavigator.current
    val canPush = rememberRepoHeader(repo)?.canWrite == true
    val participation by model.participation.state.collectAsStateWithLifecycle()
    RepoScaffold(repo, RepoTab.Insights) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
            when (val current = participation) {
                LoadState.Loading -> SkeletonBox(Modifier.fillMaxWidth().padding(16.dp).height(CHART_HEIGHT + 56.dp))
                is LoadState.Loaded -> if (current.value.all.sum() > 0) CommitsOfLastYear(current.value)
                is LoadState.Failed -> Unit
            }
            InsightsTopic.entries.filter { it != InsightsTopic.Traffic || canPush }.forEach { topic ->
                TopicRow(topic.title, topic.description, topic.icon, Octicons.ChevronRight16) { onOpen(topic) }
            }
            TopicRow(
                "Forks", "Copies of this repository", Octicons.RepoForked16, Octicons.ChevronRight16,
            ) { navigator.navigate(Route.Forks(repo)) }
            Divider(Modifier.padding(vertical = 8.dp))
            val web = navigator.webUrl(Route.Repo(repo))
            TopicRow(
                "Network", "Branches and forks as a graph, on the website", Octicons.GitBranch16, Octicons.LinkExternal16,
            ) { navigator.openInBrowser("$web/network") }
            TopicRow(
                "Dependents", "Repositories that use this one, on the website", Octicons.PackageDependents16, Octicons.LinkExternal16,
            ) {
                navigator.openInBrowser("$web/network/dependents")
            }
        }
    }
}

private val CHART_HEIGHT = 120.dp

@Composable
private fun CommitsOfLastYear(participation: Participation) {
    val style = SeriesStyle("commits", ChartColors.commits)
    val data = remember(
        participation, style.color,
    ) { participation.toWeeks(Clock.System.todayIn(TimeZone.UTC)).toChart(IntervalLength.Week, style) }
    Column {
        ChartPanel(data, ChartKind.Bars, "in the last year", Modifier.padding(vertical = 16.dp), height = CHART_HEIGHT)
        Divider()
    }
}

@Composable
private fun TopicRow(title: String, description: String, icon: ImageVector, trailing: ImageVector, onClick: () -> Unit) {
    ActionListItem(
        text = title,
        description = description,
        icon = icon,
        onClick = onClick,
        trailing = { Octicon(trailing, null, tint = PrimerTheme.colors.foreground.muted) },
    )
}
