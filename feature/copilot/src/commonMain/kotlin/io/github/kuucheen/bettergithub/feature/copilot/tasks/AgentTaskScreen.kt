package io.github.kuucheen.bettergithub.feature.copilot.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.formatShort
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserLink
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.copilot.shared.PollWhileVisible
import io.github.kuucheen.bettergithub.feature.copilot.shared.PullInfo
import io.github.kuucheen.bettergithub.feature.copilot.shared.WebsiteRow
import io.github.kuucheen.bettergithub.feature.copilot.shared.shareItems
import kotlin.time.Duration.Companion.seconds
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val COLLAPSED_LINES = 8

@Composable
internal fun AgentTaskScreen(repo: RepoId?, taskId: String, model: AgentTaskModel = koinViewModel { parametersOf(repo, taskId) }) {
    val navigator = LocalNavigator.current
    val state by model.task.state.collectAsStateWithLifecycle()
    var followingUp by rememberSaveable { mutableStateOf(false) }
    val task = state.valueOrNull
    val start = task?.followUp()
    ShowMessages(model)
    PollWhileVisible(task?.state?.isActive == true, 10.seconds, model::poll)
    if (followingUp && start != null) {
        NewTaskPage(start, onClose = { followingUp = false })
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Agent task", subtitle = (task?.repo ?: repo)?.toString(), onBack = navigator::back) {
            val allTasks = task?.repo?.let { MenuItem("All tasks of ${it.name}", Octicons.Agent16) { navigator.navigate(Route.AgentTasks(it)) } }
            val menu = listOfNotNull(allTasks) + task?.url?.let(navigator::shareItems).orEmpty()
            if (menu.isNotEmpty()) ActionMenu(menu) { open -> KebabButton(open) }
        }
        LoadContent(model.task) { TaskContent(it, onFollowUp = { followingUp = true }.takeIf { start != null }) }
    }
}

/** Further work on the branch of this task, or null when it has none yet or is still being worked on. */
internal fun AgentTask.followUp(): TaskStart? =
    if (state.isActive || repo == null || branch == null || baseBranch == null) null else TaskStart(repo, baseBranch, branch)

@Composable
private fun TaskContent(task: AgentTask, onFollowUp: (() -> Unit)?) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item(key = "header") { TaskHeader(task) }
        item(key = "result") { TaskResult(task) }
        if (onFollowUp != null) {
            item(key = "follow-up") {
                Button(
                    "Start a follow-up task",
                    onFollowUp,
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    leadingIcon = Octicons.Copilot16,
                )
            }
        }
        item(key = "sessions") { SectionHeader("Sessions", Modifier.padding(top = 8.dp), count = task.sessions.size) }
        items(task.sessions, key = AgentSession::id) { SessionCard(it, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        task.url?.let { url -> item(key = "website") { TaskWebsite(task, url) } }
    }
}

@Composable
private fun TaskHeader(task: AgentTask) {
    val style = task.state.style()
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SelectionContainer { Text(task.title, style = PrimerTheme.typography.titleLarge) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            StateLabel(task.state.title, style.icon, style.background)
            if (task.isArchived) Label("Archived", variant = LabelVariant.Attention)
            task.customAgent?.let { Label(it, variant = LabelVariant.Muted) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val started = "started this ${task.createdAt.relativeTime()}"
            task.creator?.let { UserLink(it.login, it.avatarUrl) }
            Text(
                if (task.creator == null) started.replaceFirstChar { it.uppercase() } else started,
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

/** What the agent made: a pull request, or at least a branch. */
@Composable
private fun TaskResult(task: AgentTask) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        if (task.state == TaskState.WaitingForUser) {
            Banner(
                "GitHub only accepts the answer on its website.",
                variant = BannerVariant.Warning,
                title = "Copilot has a question for you",
                action = task.url?.let { url -> { Button("Answer on github.com", { navigator.openInBrowser(url) }, trailingIcon = Octicons.LinkExternal16) } },
            )
        }
        val branch = task.branch
        when {
            task.pull != null -> PullCard(task.pull) { navigator.navigate(Route.Pull(task.pull.repo, task.pull.number)) }
            branch != null && task.repo != null -> BorderBox {
                ActionListItem(
                    onClick = { navigator.navigate(Route.Tree(task.repo, branch)) },
                    leading = { Octicon(Octicons.GitBranch16, null, tint = PrimerTheme.colors.foreground.muted) },
                ) {
                    BranchName(branch)
                    Text("No pull request yet", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
                }
            }
            task.state.isActive -> Text("Copilot hasn't pushed anything yet.", color = PrimerTheme.colors.foreground.muted)
        }
    }
}

@Composable
private fun PullCard(pull: PullInfo, onClick: () -> Unit) {
    val foreground = PrimerTheme.colors.foreground
    BorderBox {
        ActionListItem(onClick = onClick, verticalAlignment = Alignment.Top, leading = { StateIcon(pull.state, Modifier.padding(top = 2.dp)) }) {
            Text(titleText(pull.title), style = PrimerTheme.typography.titleSmall)
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text("#${pull.number} · ${pull.state.title}", Modifier.weight(1f), style = PrimerTheme.typography.caption, color = foreground.muted)
                Text("+${formatNumber(pull.additions)}", style = PrimerTheme.typography.caption, color = foreground.success)
                Text("−${formatNumber(pull.deletions)}", style = PrimerTheme.typography.caption, color = foreground.danger)
            }
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                BranchName(pull.base, Modifier.weight(1f, fill = false))
                Octicon(Octicons.ArrowLeft16, "from", tint = foreground.muted, size = 14.dp)
                BranchName(pull.head, Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun SessionCard(session: AgentSession, modifier: Modifier) {
    val muted = PrimerTheme.colors.foreground.muted
    val style = session.state.style()
    BorderBox(
        modifier,
        header = {
            Octicon(style.icon, session.state.title, tint = style.foreground)
            Text(
                session.title,
                Modifier.weight(1f).padding(horizontal = 8.dp),
                style = PrimerTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) {
        session.prompt?.let {
            Prompt(it)
            Divider()
        }
        session.error?.let { Banner(it, Modifier.padding(12.dp), BannerVariant.Critical, title = "This session failed") }
        FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(6.dp)) {
            IconText(session.startedAt.relativeTime(), Octicons.Calendar16, color = muted)
            session.duration?.let { IconText(it.formatShort(), Octicons.Stopwatch16) }
            session.model?.let { IconText(it, Octicons.Cpu16) }
            session.usage?.let { IconText(it, Octicons.CreditCard16) }
        }
    }
}

/** What the agent was told. Long prompts can be unfolded. */
@Composable
private fun Prompt(text: String) {
    var expanded by rememberSaveable(text) { mutableStateOf(false) }
    var isLong by remember(text) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(enabled = isLong) { expanded = !expanded }.padding(16.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            text,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) isLong = it.hasVisualOverflow },
        )
        if (isLong) LinkText(if (expanded) "Show less" else "Show more", { expanded = !expanded })
    }
}

@Composable
private fun TaskWebsite(task: AgentTask, url: String) {
    val navigator = LocalNavigator.current
    val description = if (task.state.isActive) "Stopping and steering Copilot only works on the website" else "GitHub only shows it on the website"
    WebsiteRow("Session log on github.com", description, { navigator.openInBrowser(url) }, Modifier.padding(top = 8.dp))
}
