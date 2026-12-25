package io.github.kuucheen.bettergithub.feature.copilot.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.automations.AutomationList
import io.github.kuucheen.bettergithub.feature.copilot.shared.COPILOT_CHAT_URL
import io.github.kuucheen.bettergithub.feature.copilot.shared.PollWhileVisible
import io.github.kuucheen.bettergithub.feature.copilot.shared.PullInfo
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryPicker
import kotlin.time.Duration.Companion.seconds
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
internal fun AgentTasksScreen(repo: RepoId?, model: AgentTasksModel = koinViewModel { parametersOf(repo) }) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var starting by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    if (starting) {
        NewTaskPage(TaskStart(repo), onClose = { starting = false })
        return
    }
    Column(Modifier.fillMaxSize()) {
        AgentsTopBar(repo, model.login)
        UnderlineNav(listOf(NavTab("Tasks", Octicons.Agent16), NavTab("Automations", Octicons.Workflow16)), tab, { tab = it })
        Box(Modifier.weight(1f)) {
            if (tab == 0) TaskList(repo, model) else AutomationList(repo)
            if (tab == 0) {
                Button(
                    "New agent task",
                    { starting = true },
                    Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
                    variant = ButtonVariant.Primary,
                    leadingIcon = Octicons.Plus16,
                )
            }
        }
    }
}

@Composable
private fun AgentsTopBar(repo: RepoId?, login: String?) {
    val navigator = LocalNavigator.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    val webUrl = navigator.webUrl(Route.AgentTasks(repo))
    val menu = listOfNotNull(
        MenuItem("Tasks of a repository", Octicons.Repo16) { choosing = true }.takeIf { repo == null },
        login?.let { MenuItem("Copilot Spaces", Octicons.Stack16) { navigator.navigate(Route.CopilotSpaces(it)) } },
        MenuItem("Copilot Chat", Octicons.Copilot16, description = "Opens in the browser") { navigator.openInBrowser(COPILOT_CHAT_URL) },
        webUrl?.let { url -> MenuItem("Open in browser", Octicons.LinkExternal16, startsGroup = true) { navigator.openInBrowser(url) } },
    )
    TopBar("Agents", subtitle = repo?.toString(), onBack = navigator::back, divider = false) {
        ActionMenu(menu) { open -> KebabButton(open) }
    }
    if (choosing) {
        RepositoryPicker(
            selected = null,
            onSelect = { navigator.navigate(Route.AgentTasks(it.repo)) },
            onDismiss = { choosing = false },
        )
    }
}

@Composable
private fun TaskList(repo: RepoId?, model: AgentTasksModel) {
    val navigator = LocalNavigator.current
    val filter by model.filter.collectAsStateWithLifecycle()
    val state by model.tasks.state.collectAsStateWithLifecycle()
    PollWhileVisible(state.items.any { it.state.isActive }, 15.seconds, model::poll)
    PagedList(
        pager = model.tasks,
        key = AgentTask::id,
        // The button at the bottom must not cover the last entry.
        contentPadding = PaddingValues(bottom = 88.dp),
        header = { item(key = "filters") { TaskFilters(repo, filter, model::setFilter) } },
        empty = {
            if (filter == TaskFilter()) {
                Blankslate(
                    "No agent tasks yet",
                    description = "Describe a change, and Copilot works on it in the background and opens a pull request.",
                    icon = Octicons.Agent24,
                )
            } else {
                Blankslate("No tasks match these filters", icon = Octicons.Agent24) {
                    Button("Clear filters", { model.setFilter(TaskFilter()) })
                }
            }
        },
    ) { task -> TaskRow(task, showRepo = repo == null) { navigator.navigate(Route.AgentTask(task.repo ?: repo, task.id)) } }
}

@Composable
private fun TaskFilters(repo: RepoId?, filter: TaskFilter, onChange: (TaskFilter) -> Unit) {
    FilterBar {
        val states = TaskStateFilter.entries.map { MenuItem(it.title, selected = it == filter.state) { onChange(filter.copy(state = it)) } }
        ActionMenu(states) { open ->
            FilterChip(if (filter.state == TaskStateFilter.All) "State" else filter.state.title, filter.state != TaskStateFilter.All, open)
        }
        if (repo != null) FilterChip("Created by me", filter.mine, { onChange(filter.copy(mine = !filter.mine)) }, dropdown = false)
        FilterChip("Archived", filter.archived, { onChange(filter.copy(archived = !filter.archived)) }, dropdown = false)
        val orders = TaskOrder.entries.map { MenuItem(it.title, selected = it == filter.order) { onChange(filter.copy(order = it)) } }
        ActionMenu(orders) { open -> FilterChip(filter.order.title, filter.order != TaskOrder.Updated, open) }
    }
}

@Composable
internal fun TaskRow(task: AgentTask, showRepo: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    val style = task.state.style()
    ActionListItem(
        onClick = onClick,
        verticalAlignment = Alignment.Top,
        leading = { Octicon(style.icon, task.state.title, Modifier.padding(top = 2.dp), tint = style.foreground) },
    ) {
        if (showRepo && task.repo != null) {
            Text("${task.repo}", style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        }
        Text(task.title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val details = listOfNotNull(
                task.state.title,
                plural(task.sessionCount, "session").takeIf { task.sessionCount > 1 },
                task.updatedAt.relativeTime(),
            )
            Text(
                details.joinToString(" · "),
                Modifier.weight(1f),
                style = PrimerTheme.typography.caption,
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            task.pull?.let { PullNumber(it) }
        }
    }
}

@Composable
private fun PullNumber(pull: PullInfo) {
    val style = pull.state.style()
    IconText("#${pull.number}", style.icon, iconColor = style.foreground)
}
