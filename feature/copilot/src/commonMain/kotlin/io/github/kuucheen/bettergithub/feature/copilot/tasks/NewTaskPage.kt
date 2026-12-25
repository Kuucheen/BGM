package io.github.kuucheen.bettergithub.feature.copilot.tasks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.shared.BranchPicker
import io.github.kuucheen.bettergithub.feature.copilot.shared.FormPage
import io.github.kuucheen.bettergithub.feature.copilot.shared.MenuField
import io.github.kuucheen.bettergithub.feature.copilot.shared.MenuOption
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.copilot.shared.SelectField
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class Picker { Repository, Branch }

@Composable
internal fun NewTaskPage(
    start: TaskStart,
    onClose: () -> Unit,
    model: NewTaskModel = koinViewModel(key = "$start") { parametersOf(start) },
) {
    val navigator = LocalNavigator.current
    val task by model.task.collectAsStateWithLifecycle()
    val setup by model.setup.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf<Picker?>(null) }
    ShowMessages(model)
    FormPage(
        title = if (task.headBranch == null) "New agent task" else "Follow-up task",
        subtitle = start.repo?.toString(),
        submitText = "Start",
        onSubmit = {
            model.start { route ->
                onClose()
                navigator.navigate(route)
            }
        },
        onClose = onClose,
        canSubmit = task.canStart,
        submitting = NewTaskModel.START in running,
    ) {
        AvailabilityBanner(task, setup)
        FormField("Prompt", required = true, hint = "Describe the change like you would to a colleague who doesn't know the code yet.") {
            TextInput(
                task.prompt,
                { text -> model.change { it.copy(prompt = text) } },
                placeholder = if (task.headBranch == null) "Fix a bug, add a feature, write tests…" else "What should change?",
                minLines = 6,
            )
        }
        if (start.repo == null) {
            FormField("Repository", required = true) {
                SelectField(task.repo?.toString(), "Select a repository", { picker = Picker.Repository }, icon = Octicons.Repo16)
            }
        }
        val head = task.headBranch
        if (head != null) {
            FormField("Continue on", hint = "Copilot adds its commits to this branch and its pull request.") { BranchName(head) }
        } else {
            FormField("Base branch", hint = "Copilot starts from here and works on a new branch.") {
                SelectField(
                    task.baseBranch ?: setup?.defaultBranch,
                    if (task.repo == null) "Select a repository first" else "Default branch",
                    { picker = Picker.Branch },
                    icon = Octicons.GitBranch16,
                    enabled = task.repo != null,
                )
            }
        }
        AgentFields(task, setup, model)
    }
    val repo = task.repo
    when (picker) {
        Picker.Repository -> RepositoryPicker(null, { model.selectRepository(it.repo) }, { picker = null })
        Picker.Branch -> if (repo != null) {
            BranchPicker(repo, task.baseBranch ?: setup?.defaultBranch, { name -> model.change { it.copy(baseBranch = name) } }, { picker = null })
        }
        null -> Unit
    }
}

@Composable
private fun AgentFields(task: NewTask, setup: AgentSetup?, model: NewTaskModel) {
    val agents = setup?.customAgents.orEmpty()
    if (agents.isNotEmpty()) {
        FormField("Agent", hint = "Custom agents come from .github/agents in the repository.") {
            MenuField(
                listOf(MenuOption<String?>(null, "Copilot")) + agents.map { MenuOption(it, it) },
                task.customAgent,
                { agent -> model.change { it.copy(customAgent = agent) } },
                icon = Octicons.Agent16,
            )
        }
    }
    FormField("Model", hint = "Your plan and your organization decide which of them you can use.") {
        MenuField(
            listOf(MenuOption<String?>(null, "Auto", "GitHub picks one")) + AGENT_MODELS.map { (id, name) -> MenuOption(id, name) },
            task.model,
            { chosen -> model.change { it.copy(model = chosen) } },
            icon = Octicons.Cpu16,
        )
    }
    if (task.headBranch == null) {
        CheckboxRow(
            "Open a pull request",
            task.createPull,
            { checked -> model.change { it.copy(createPull = checked) } },
            description = "Otherwise Copilot only pushes a branch.",
        )
    }
}

/** Says before anybody writes a long prompt what might be in the way of starting it. */
@Composable
private fun AvailabilityBanner(task: NewTask, setup: AgentSetup?) {
    val navigator = LocalNavigator.current
    val isOff = setup?.hasCopilot == false
    val webUrl = navigator.webUrl(Route.AgentTasks(task.repo)) ?: return
    Banner(
        if (isOff) {
            "GitHub doesn't offer Copilot's cloud agent to you in ${task.repo}. Its owner may have turned it off, or your plan doesn't include it."
        } else {
            "GitHub lets apps start tasks only with Copilot Business or Copilot Enterprise. With another plan, use the website."
        },
        variant = if (isOff) BannerVariant.Warning else BannerVariant.Info,
        action = { Column(Modifier.padding(top = 4.dp)) { LinkText("Start on github.com", { navigator.openInBrowser(webUrl) }) } },
    )
}
