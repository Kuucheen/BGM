package io.github.kuucheen.bettergithub.feature.insights.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.ProgressSegment
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.insights.charts.ChartColors
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val TOP_COMMITTERS = 8

@Composable
internal fun PulsePage(repo: RepoId) {
    var period by rememberSaveable { mutableStateOf(PulsePeriod.Week) }
    val model = koinViewModel<PulseModel>(key = "pulse:$repo:$period") { parametersOf(repo, period) }
    ShowMessages(model)
    Column {
        SegmentedControl(
            PulsePeriod.entries.map { it.title }, period.ordinal, { period = PulsePeriod.entries[it] }, Modifier.padding(16.dp),
        )
        LoadContent(model.pulse) { PulseContent(repo, it, model) }
    }
}

@Composable
private fun PulseContent(repo: RepoId, pulse: Pulse, model: PulseModel) {
    val navigator = LocalNavigator.current
    val commits by model.commits.state.collectAsStateWithLifecycle()
    val hasIssues = rememberRepoHeader(repo)?.hasIssues ?: true
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "overview") {
            Overview(
                pulse, hasIssues,
                onPulls = { navigator.navigate(Route.Pulls(repo, it)) }, onIssues = { navigator.navigate(Route.Issues(repo, it)) },
                searches = model.searches,
            )
        }
        if (commits is LoadState.Loading) item(key = "commits") { CommitsPlaceholder() }
        commits.valueOrNull?.takeIf { it.commits > 0 }?.let { summary ->
            item(key = "commits") { Commits(repo, summary) }
        }
        releases(repo, pulse.releases)
        section("Merged pull requests", pulse.mergedPulls, "merged", repo) { Route.Pulls(repo, model.searches.mergedPulls) }
        section("New pull requests", pulse.openedPulls, "opened", repo) { Route.Pulls(repo, model.searches.openedPulls) }
        section("Closed issues", pulse.closedIssues, "closed", repo) { Route.Issues(repo, model.searches.closedIssues) }
        section("New issues", pulse.openedIssues, "opened", repo) { Route.Issues(repo, model.searches.openedIssues) }
        section("Unresolved conversations", pulse.unresolved, "updated", repo) { null }
        if (pulse.isQuiet && commits.valueOrNull?.commits == 0) {
            item(key = "quiet") {
                Blankslate("Nothing happened", description = "There was no activity in this period.", icon = Octicons.Pulse24)
            }
        }
    }
}

@Composable
private fun Overview(pulse: Pulse, hasIssues: Boolean, searches: PulseSearches, onPulls: (String) -> Unit, onIssues: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(20.dp)) {
        Activity(
            title = plural(pulse.activePulls, "active pull request"),
            done = Counter("Merged", pulse.mergedPulls.count, SubjectState.PullMerged) { onPulls(searches.mergedPulls) },
            new = Counter("Open", pulse.openedPulls.count, SubjectState.PullOpen) { onPulls(searches.openedPulls) },
        )
        if (hasIssues) {
            Activity(
                title = plural(pulse.activeIssues, "active issue"),
                done = Counter("Closed", pulse.closedIssues.count, SubjectState.IssueClosed) { onIssues(searches.closedIssues) },
                new = Counter("New", pulse.openedIssues.count, SubjectState.IssueOpen) { onIssues(searches.openedIssues) },
            )
        }
    }
}

private class Counter(val title: String, val count: Int, val state: SubjectState, val onClick: () -> Unit)

/** What was finished and what was started, as a bar with the numbers below it. */
@Composable
private fun Activity(title: String, done: Counter, new: Counter) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        val total = (done.count + new.count).coerceAtLeast(1).toFloat()
        ProgressBar(listOf(done, new).map { ProgressSegment(it.count / total, it.state.style().background) }, Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth()) {
            CounterTile(done, Modifier.weight(1f))
            CounterTile(new, Modifier.weight(1f))
        }
    }
}

@Composable
private fun CounterTile(counter: Counter, modifier: Modifier) {
    Row(
        modifier.height(44.dp).clickable(enabled = counter.count > 0, onClick = counter.onClick),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        StateIcon(counter.state)
        Text(formatNumber(counter.count), style = PrimerTheme.typography.titleMedium)
        Text(counter.title, color = PrimerTheme.colors.foreground.muted)
    }
}

@Composable
private fun CommitsPlaceholder() {
    Divider()
    SectionHeader("Commits")
    SkeletonList(rows = 3)
}

@Composable
private fun Commits(repo: RepoId, summary: PulseCommits) {
    val colors = PrimerTheme.colors.foreground
    val bold = SpanStyle(fontWeight = FontWeight.SemiBold)
    Column {
        Divider()
        SectionHeader("Commits")
        Text(
            buildAnnotatedString {
                append("Excluding merges, ")
                withStyle(bold) { append(plural(summary.committers.size, "author")) }
                append(if (summary.committers.size == 1) " has pushed " else " have pushed ")
                withStyle(bold) { append((if (summary.isComplete) "" else "at least ") + plural(summary.commits, "commit")) }
                append(" to ${summary.branch}, with ")
                withStyle(bold.copy(color = colors.success)) { append(plural(summary.additions, "addition")) }
                append(" and ")
                withStyle(bold.copy(color = colors.danger)) { append(plural(summary.deletions, "deletion")) }
                append('.')
            },
            Modifier.padding(horizontal = 16.dp),
        )
        val max = summary.committers.first().commits
        Column(Modifier.padding(vertical = 12.dp)) {
            summary.committers.take(TOP_COMMITTERS).forEach { CommitterRow(repo, it, max) }
        }
    }
}

/** One bar of the chart of top committers. */
@Composable
private fun CommitterRow(repo: RepoId, committer: Committer, max: Int) {
    val navigator = LocalNavigator.current
    val login = committer.login
    Row(
        Modifier.fillMaxWidth().clickable(enabled = login != null) { navigator.navigate(Route.Commits(repo, author = login)) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Avatar(committer.avatarUrl, null, size = 28.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
            Text(committer.name, style = PrimerTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(
                Modifier.fillMaxWidth(committer.commits.toFloat() / max).height(8.dp).background(
                    ChartColors.commits, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                ),
            )
        }
        Text(formatNumber(committer.commits), Modifier.width(40.dp), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

private fun LazyListScope.releases(repo: RepoId, releases: List<PulseRelease>) {
    if (releases.isEmpty()) return
    item(key = "releases") {
        Divider()
        SectionHeader(if (releases.size == 1) "Release published" else "Releases published", count = releases.size)
    }
    items(releases, key = { "release:${it.tag}" }) { release ->
        val navigator = LocalNavigator.current
        ActionListItem(
            onClick = { navigator.navigate(Route.Release(repo, release.tag)) },
            leading = { Octicon(Octicons.Tag16, null, tint = PrimerTheme.colors.foreground.muted) },
            trailing = { if (release.isPrerelease) Label("Pre-release", variant = LabelVariant.Attention) },
        ) {
            Text(release.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Subtitle(listOfNotNull(release.author, "published", release.publishedAt.relativeTime()).joinToString(" "))
        }
    }
}

private fun LazyListScope.section(title: String, section: PulseSection, verb: String, repo: RepoId, all: () -> Route?) {
    if (section.count == 0) return
    item(key = title) {
        val navigator = LocalNavigator.current
        val route = all().takeIf { section.count > section.entries.size }
        Divider()
        SectionHeader(title, count = section.count) { if (route != null) LinkText("Show all", { navigator.navigate(route) }) }
    }
    items(section.entries, key = { "$title:${it.number}" }) { entry ->
        val navigator = LocalNavigator.current
        ActionListItem(
            onClick = { navigator.navigate(if (entry.isPull) Route.Pull(repo, entry.number) else Route.Issue(repo, entry.number)) },
            leading = { StateIcon(entry.state) },
            verticalAlignment = Alignment.Top,
        ) {
            Text(titleText(entry.title), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Subtitle("#${entry.number}${entry.author?.let { " by $it" }.orEmpty()} $verb ${entry.time.relativeTime()}")
        }
    }
}

@Composable
private fun Subtitle(text: String) {
    Text(
        text,
        style = PrimerTheme.typography.caption,
        color = PrimerTheme.colors.foreground.muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
