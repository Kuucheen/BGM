package io.github.kuucheen.bettergithub.feature.code.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefButton
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun CommitsScreen(start: Location, author: String?, model: CommitsModel = koinViewModel { parametersOf(start, author) }) {
    val navigator = LocalNavigator.current
    val location by model.location.collectAsStateWithLifecycle()
    val state by model.commits.state.collectAsStateWithLifecycle()
    val firstOfDay = remember(state.items) {
        state.items.distinctBy { it.date.formatDate(alwaysShowYear = true) }.mapTo(mutableSetOf()) { it.sha }
    }
    ShowMessages(model)
    Column {
        TopBar(
            title = "Commits",
            subtitle = if (location.path.isEmpty()) "${location.repo}" else location.path,
            onBack = navigator::back,
            actions = {
                navigator.webUrl(Route.Commits(location.repo, location.ref, location.path.ifEmpty { null }))?.let { url ->
                    val items = listOf(
                        MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) },
                        MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
                    )
                    ActionMenu(items) { open -> KebabButton(open) }
                }
            },
        )
        CommitFilters(model, location)
        Divider()
        PagedList(
            pager = model.commits,
            key = { it.sha },
            empty = {
                Blankslate(
                    "No commits found",
                    description = "There aren't any commits for this selection.",
                    icon = Octicons.GitCommit24,
                )
            },
        ) { commit ->
            if (commit.sha in firstOfDay) DayHeading(commit)
            CommitListItem(location.repo, commit, filePath = location.path.ifEmpty { null })
        }
    }
}

@Composable
private fun DayHeading(commit: CommitSummary) {
    Row(
        Modifier.fillMaxWidth().background(PrimerTheme.colors.background.inset).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.GitCommit16, null, tint = PrimerTheme.colors.foreground.muted)
        Text(
            "Commits on ${commit.date.formatDate(alwaysShowYear = true)}",
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

@Composable
private fun CommitFilters(model: CommitsModel, location: Location) {
    val navigator = LocalNavigator.current
    val filter by model.filter.collectAsStateWithLifecycle()
    val defaultBranch by model.defaultBranch.collectAsStateWithLifecycle()
    var choosingAuthor by remember { mutableStateOf(false) }
    var choosingDates by remember { mutableStateOf(false) }
    FilterBar {
        RefButton(location.repo, location.ref ?: defaultBranch, { ref ->
            navigator.replace(Route.Commits(location.repo, ref, location.path.ifEmpty { null }, filter.author))
        })
        FilterChip(filter.author ?: "All users", filter.author != null, { choosingAuthor = true }, icon = Octicons.Person16)
        FilterChip(dateLabel(filter), filter.since != null || filter.until != null, { choosingDates = true }, icon = Octicons.Calendar16)
    }
    if (choosingAuthor) AuthorPanel(model, filter) { choosingAuthor = false }
    if (choosingDates) DateRangeSheet(filter, model::changeFilter) { choosingDates = false }
}

@Composable
private fun AuthorPanel(model: CommitsModel, filter: CommitFilter, onDismiss: () -> Unit) {
    val state by model.authors.state.collectAsStateWithLifecycle()
    SelectPanel(
        title = "Filter by user",
        items = state.items,
        selected = state.items.filterTo(mutableSetOf()) { it.login == filter.author },
        onApply = { selected -> model.changeFilter(filter.copy(author = selected.firstOrNull()?.login)) },
        onDismiss = onDismiss,
        searchText = { "${it.login} ${it.name.orEmpty()}" },
        multiSelect = false,
        loading = state.loading,
        placeholder = "Find a user",
        onSearch = model::searchAuthors,
    ) { user ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Avatar(user.avatarUrl, null, size = 24.dp)
            Text(user.login, fontWeight = FontWeight.SemiBold)
            user.name?.let { Text(it, color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

private fun dateLabel(filter: CommitFilter): String = when {
    filter.since != null && filter.until != null -> "${filter.since} – ${filter.until}"
    filter.since != null -> "Since ${filter.since}"
    filter.until != null -> "Until ${filter.until}"
    else -> "All time"
}

@Composable
private fun DateRangeSheet(filter: CommitFilter, onChange: (CommitFilter) -> Unit, onDismiss: () -> Unit) {
    var since by remember { mutableStateOf(filter.since?.toString().orEmpty()) }
    var until by remember { mutableStateOf(filter.until?.toString().orEmpty()) }
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val apply = { from: LocalDate?, to: LocalDate? ->
        onDismiss()
        onChange(filter.copy(since = from, until = to))
    }
    BottomSheet(onDismiss, "Filter by date") {
        ActionListItem("All time", onClick = { apply(null, null) })
        ActionListItem("Last 7 days", onClick = { apply(today.minus(7, DateTimeUnit.DAY), null) })
        ActionListItem("Last 30 days", onClick = { apply(today.minus(30, DateTimeUnit.DAY), null) })
        ActionListItem("Last year", onClick = { apply(today.minus(1, DateTimeUnit.YEAR), null) })
        Divider()
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DateField("From", since, { since = it }, Modifier.weight(1f))
                DateField("Until", until, { until = it }, Modifier.weight(1f))
            }
            val valid = listOf(since, until).all { it.isBlank() || parseDate(it) != null } && (since + until).isNotBlank()
            Button("Apply", { apply(parseDate(since), parseDate(until)) }, Modifier.fillMaxWidth(), ButtonVariant.Primary, enabled = valid)
        }
    }
}

@Composable
private fun DateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    val wrong = value.length >= 10 && parseDate(value) == null
    FormField(label, modifier, error = if (wrong) "Not a date" else null) {
        TextInput(value, onChange, placeholder = "YYYY-MM-DD", isError = wrong)
    }
}

private fun parseDate(text: String): LocalDate? = LocalDate.Formats.ISO.parseOrNull(text.trim())
