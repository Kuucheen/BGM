package io.github.kuucheen.bettergithub.feature.actions.dispatch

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.actions.api.Workflow
import io.github.kuucheen.bettergithub.feature.actions.shared.BranchPanel
import io.github.kuucheen.bettergithub.feature.actions.workflow.DispatchInput
import io.github.kuucheen.bettergithub.feature.actions.workflow.InputType
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Offers to start [workflow], if its file says that this is possible. */
@Composable
fun DispatchBanner(
    repo: RepoId,
    workflow: Workflow,
    defaultBranch: String?,
    onStarted: () -> Unit,
    model: DispatchModel = koinViewModel(key = "dispatch:$repo:${workflow.id}") { parametersOf(repo, workflow.id, workflow.path) },
) {
    val file by model.file.state.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    ShowMessages(model)
    if (file.valueOrNull?.inputs == null && !open) return
    BorderBox(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text("This workflow can be started manually.", Modifier.weight(1f), style = PrimerTheme.typography.bodySmall)
            Button("Run workflow", { open = true }, size = ButtonSize.Small, leadingIcon = Octicons.Play16)
        }
    }
    if (open && defaultBranch != null) {
        DispatchSheet(repo, workflow, defaultBranch, model, onStarted, onDismiss = { open = false })
    }
}

@Composable
private fun DispatchSheet(
    repo: RepoId,
    workflow: Workflow,
    defaultBranch: String,
    model: DispatchModel,
    onStarted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val branch by model.branch.collectAsStateWithLifecycle()
    val file by model.file.state.collectAsStateWithLifecycle()
    val values by model.values.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var choosingBranch by remember { mutableStateOf(false) }
    val loaded = file as? LoadState.Loaded
    val inputs = loaded?.value?.inputs
    BottomSheet(onDismiss, title = "Run ${workflow.title}") {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Use workflow from") {
                FilterChip(branch ?: defaultBranch, false, { choosingBranch = true }, icon = Octicons.GitBranch16)
            }
            when {
                file is LoadState.Failed -> Banner((file as LoadState.Failed).error.message, variant = BannerVariant.Critical)
                loaded == null || loaded.refreshing -> Spinner(size = 24.dp)
                inputs == null -> Banner("On this branch, the workflow can't be started manually.", variant = BannerVariant.Warning)
                else -> inputs.forEach { input -> InputField(input, values[input.name] ?: input.default, model) }
            }
            Button(
                "Run workflow",
                {
                    model.start(inputs.orEmpty(), defaultBranch) { runId ->
                        onDismiss()
                        if (runId != null) navigator.navigate(Route.WorkflowRun(repo, runId)) else onStarted()
                    }
                },
                Modifier.fillMaxWidth(),
                ButtonVariant.Primary,
                enabled = inputs != null && !loaded.refreshing && inputs.all { problem(it, values[it.name] ?: it.default) == null },
                loading = running.isNotEmpty(),
            )
        }
    }
    if (choosingBranch) {
        BranchPanel(model.branches, branch ?: defaultBranch, model::chooseBranch, { choosingBranch = false }, first = defaultBranch)
    }
}

@Composable
private fun InputField(input: DispatchInput, value: String, model: DispatchModel) {
    val label = input.description ?: input.name
    val change = { new: String -> model.enter(input, new) }
    val problem = problem(input, value).takeIf { value.isNotEmpty() }
    when (input.type) {
        InputType.Boolean -> CheckboxRow(label, value == "true", { change(it.toString()) })
        InputType.Choice -> FormField(label, required = input.required) { ChoiceField(label, input.options, value, change) }
        InputType.Environment -> FormField(label, required = input.required) {
            val environments by model.environments.state.collectAsStateWithLifecycle()
            ChoiceField(label, environments.valueOrNull.orEmpty(), value, change)
        }
        InputType.Text, InputType.Number -> FormField(label, required = input.required, error = problem) {
            TextInput(
                value, change,
                isError = problem != null,
                keyboardType = if (input.type == InputType.Number) KeyboardType.Decimal else KeyboardType.Text,
            )
        }
    }
}

@Composable
private fun ChoiceField(title: String, options: List<String>, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilterChip(value.ifEmpty { "Choose" }, false, { open = true })
    if (open) {
        SelectPanel(
            title = title,
            items = options,
            selected = setOf(value),
            onApply = { onChange(it.first()) },
            onDismiss = { open = false },
            searchText = { it },
            multiSelect = false,
        ) { Text(it) }
    }
}
