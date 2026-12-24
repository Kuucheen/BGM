package io.github.kuucheen.bettergithub.feature.repo.activity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.repo.overview.RefPicker
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class OpenFilter { Branch, Type, Actor, Period }

@Composable
fun ActivityScreen(repo: RepoId, model: ActivityModel = koinViewModel(key = "activity:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Activity", subtitle = "$repo", onBack = navigator::back)
        Filters(repo, model)
        Divider()
        PagedList(
            model.entries, ActivityEntry::id, empty = { Blankslate("No activity matches the filters", icon = Octicons.Pulse24) },
        ) { entry ->
            ActivityRow(repo, entry)
        }
    }
}

@Composable
private fun Filters(repo: RepoId, model: ActivityModel) {
    val filter by model.filter.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<OpenFilter?>(null) }
    FilterBar {
        // Tapping a chosen branch goes back to all of them, since the list of branches has no entry for that.
        val changeBranch = { if (filter.branch == null) open = OpenFilter.Branch else model.change { it.copy(branch = null) } }
        FilterChip(
            filter.branch?.name ?: "All branches",
            filter.branch != null,
            changeBranch,
            icon = Octicons.GitBranch16,
            dropdown = filter.branch == null,
        )
        FilterChip(filter.type?.title ?: "All activity", filter.type != null, { open = OpenFilter.Type }, icon = Octicons.Pulse16)
        FilterChip(filter.actor?.login ?: "All users", filter.actor != null, { open = OpenFilter.Actor }, icon = Octicons.People16)
        FilterChip(filter.period.title, filter.period != ActivityPeriod.All, { open = OpenFilter.Period }, icon = Octicons.Calendar16)
    }
    val close = { open = null }
    when (open) {
        OpenFilter.Branch -> RefPicker(
            repo = repo,
            current = null,
            defaultBranch = rememberRepoHeader(repo)?.defaultBranch,
            onPick = { ref ->
                model.change { it.copy(branch = ref) }
                close()
            },
            onDismiss = close,
        )
        OpenFilter.Type -> ChoicePanel(
            "Activity type", listOf(null) + ActivityType.entries, filter.type, { it?.title ?: "All activity" }, close,
        ) { choice ->
            model.change { it.copy(type = choice) }
        }
        OpenFilter.Period -> ChoicePanel("Time period", ActivityPeriod.entries, filter.period, ActivityPeriod::title, close) { choice ->
            model.change { it.copy(period = choice) }
        }
        OpenFilter.Actor -> ActorPanel(filter.actor, model, close)
        null -> Unit
    }
}

@Composable
private fun <T> ChoicePanel(
    title: String,
    choices: List<T>,
    selected: T,
    text: (T) -> String,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
) {
    SelectPanel(
        title = title, items = choices, selected = setOf(selected), onApply = { onSelect(it.first()) }, onDismiss = onDismiss,
        searchText = text, multiSelect = false,
    ) { Text(text(it)) }
}

/** Offers the people who appear in the entries loaded so far. */
@Composable
private fun ActorPanel(selected: ActivityActor?, model: ActivityModel, onDismiss: () -> Unit) {
    val entries by model.entries.state.collectAsStateWithLifecycle()
    val people = remember { (listOfNotNull(selected) + entries.items.mapNotNull { it.actor }).distinctBy { it.login } }
    SelectPanel(
        title = "Users",
        items = listOf(null) + people,
        selected = setOf(selected),
        onApply = { choice -> model.change { it.copy(actor = choice.first()) } },
        onDismiss = onDismiss,
        searchText = { it?.login.orEmpty() },
        multiSelect = false,
    ) { person ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (person != null) Avatar(person.avatarUrl, null)
            Text(person?.login ?: "All users")
        }
    }
}

@Composable
private fun ActivityRow(repo: RepoId, entry: ActivityEntry) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    val (icon, tint) = entry.activityType.icon()
    ActionListItem(
        onClick = {
            navigator.navigate(
                when (entry.activityType) {
                    ActivityType.BranchCreation -> Route.Commit(repo, entry.after)
                    ActivityType.BranchDeletion -> Route.Commit(repo, entry.before)
                    else -> Route.Compare(repo, entry.before, entry.after)
                },
            )
        },
        leading = { Octicon(icon, entry.activityType.title, tint = tint) },
        verticalAlignment = Alignment.Top,
    ) {
        val text = buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(entry.actor?.login ?: "Somebody") }
            append(" " + entry.activityType.verb())
        }
        Text(text)
        val openBranch = { navigator.navigate(Route.Tree(repo, entry.branch)) }
        BranchName(
            entry.branch,
            Modifier.padding(vertical = 4.dp),
            onClick = openBranch.takeIf { entry.activityType != ActivityType.BranchDeletion },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(entry.actor?.avatarUrl, null, size = 16.dp)
            Text(entry.commits(), style = PrimerTheme.typography.codeInline, color = colors.muted)
            Text("· ${entry.timestamp.relativeTime()}", style = PrimerTheme.typography.caption, color = colors.muted)
        }
    }
}

@Composable
private fun ActivityType.icon(): Pair<ImageVector, Color> {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        ActivityType.Push -> Octicons.RepoPush16 to colors.muted
        ActivityType.ForcePush -> Octicons.RepoPush16 to colors.attention
        ActivityType.PullMerge -> Octicons.GitMerge16 to colors.done
        ActivityType.QueueMerge -> Octicons.GitMergeQueue16 to colors.done
        ActivityType.BranchCreation -> Octicons.GitBranch16 to colors.success
        ActivityType.BranchDeletion -> Octicons.Trash16 to colors.danger
    }
}

private fun ActivityType.verb(): String = when (this) {
    ActivityType.Push -> "pushed to"
    ActivityType.ForcePush -> "force pushed"
    ActivityType.PullMerge -> "merged a pull request into"
    ActivityType.QueueMerge -> "merged the queue into"
    ActivityType.BranchCreation -> "created the branch"
    ActivityType.BranchDeletion -> "deleted the branch"
}

/** The commits before and after, as far as they exist. */
internal fun ActivityEntry.commits(): String =
    listOf(before, after).filter { sha -> sha.any { it != '0' } }.joinToString("...") { it.take(7) }
