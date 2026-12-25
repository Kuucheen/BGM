package io.github.kuucheen.bettergithub.feature.actions.runners

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.actions.api.Runner
import io.github.kuucheen.bettergithub.feature.actions.api.RunnerGroup
import io.github.kuucheen.bettergithub.feature.actions.details.MutedCaption
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun RunnersScreen(repo: RepoId, model: RunnersModel = koinViewModel(key = "runners:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(title = "Runners", subtitle = "$repo", onBack = navigator::back)
        when (header?.canAdminister) {
            null -> SkeletonList(avatar = false)
            false -> Blankslate(
                "Only administrators can see runners",
                description = "Ask somebody who manages this repository if you need to know which machines it uses.",
                icon = Octicons.Lock24,
            )
            true -> RunnerList(repo, model)
        }
    }
}

@Composable
private fun RunnerList(repo: RepoId, model: RunnersModel) {
    val navigator = LocalNavigator.current
    val groups by model.groups.state.collectAsStateWithLifecycle()
    val runners by model.runners.state.collectAsStateWithLifecycle()
    val setUp = {
        navigator.webUrl(Route.ActionsRunners(repo))?.let { navigator.openInBrowser("$it/new") }
        Unit
    }
    PagedList(
        model.runners,
        key = Runner::id,
        header = {
            runnerGroups(groups.valueOrNull.orEmpty())
            item(key = "title") {
                SectionHeader("Self-hosted runners", count = runners.totalCount) {
                    if (runners.items.isNotEmpty()) IconButton(Octicons.Plus16, "Add a runner on github.com", setUp)
                }
            }
        },
        placeholder = { SkeletonList(avatar = false) },
        empty = {
            Blankslate(
                "No self-hosted runners",
                description = "Jobs of this repository run on GitHub's machines. You can add your own on github.com.",
                icon = Octicons.Server24,
            ) { Button("Add a runner", setUp, trailingIcon = Octicons.LinkExternal16) }
        },
    ) { runner -> RunnerRow(runner, onRemove = { model.remove(runner) }) }
}

private fun LazyListScope.runnerGroups(groups: List<RunnerGroup>) {
    if (groups.isEmpty()) return
    item(key = "groups") { SectionHeader("Runner groups of the organization", count = groups.size) }
    items(groups, key = { "group:${it.id}" }) { group ->
        ActionListItem(
            group.name,
            description = listOfNotNull(
                if (group.visibility == "all") "All repositories" else "Selected repositories",
                "only for some workflows".takeIf { group.restrictedToWorkflows },
                "managed by the enterprise".takeIf { group.inherited },
            ).joinToString(" · "),
            icon = Octicons.Server16,
            trailing = if (group.default) { { Label("Default") } } else null,
        )
        Divider()
    }
}

@Composable
private fun RunnerRow(runner: Runner, onRemove: () -> Unit) {
    var asksRemove by remember { mutableStateOf(false) }
    val colors = PrimerTheme.colors.foreground
    val (status, color) = when {
        !runner.isOnline -> "Offline" to colors.muted
        runner.busy -> "Active" to colors.attention
        else -> "Idle" to colors.success
    }
    ActionListItem(
        leading = { Octicon(Octicons.DotFill16, null, Modifier.padding(top = 2.dp), color) },
        trailing = { IconButton(Octicons.Trash16, "Remove ${runner.name}", { asksRemove = true }) },
        verticalAlignment = Alignment.Top,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                runner.name, Modifier.weight(1f, fill = false), style = PrimerTheme.typography.titleSmall, maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (runner.ephemeral) Label("Ephemeral")
        }
        MutedCaption(listOfNotNull(status, runner.os.ifEmpty { null }, runner.version?.let { "version $it" }).joinToString(" · "))
        if (runner.labels.isNotEmpty()) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                runner.labels.forEach { Label(it.name) }
            }
        }
    }
    if (asksRemove) {
        ConfirmDialog(
            "Remove ${runner.name}?",
            "It won't get any jobs from this repository any more. The program on the machine itself has to be removed separately.",
            "Remove runner",
            onConfirm = onRemove,
            onDismiss = { asksRemove = false },
            danger = true,
        )
    }
}
