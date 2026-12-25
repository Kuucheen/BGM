package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.shared.BranchPicker
import io.github.kuucheen.bettergithub.feature.copilot.shared.FormPage
import io.github.kuucheen.bettergithub.feature.copilot.shared.MenuField
import io.github.kuucheen.bettergithub.feature.copilot.shared.MenuOption
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.copilot.shared.SelectField
import org.koin.compose.viewmodel.koinViewModel

private enum class Picker { Repository, Branch }

private val TIMEOUTS = listOf(5 to "5 minutes", 15 to "15 minutes", 30 to "30 minutes", 60 to "1 hour", 120 to "2 hours", 240 to "4 hours")
private val RETENTIONS = listOf(0 to "As soon as it stops", 1 to "1 day", 7 to "7 days", 14 to "14 days", 30 to "30 days")

@Composable
internal fun NewCodespacePage(onCreated: () -> Unit, onClose: () -> Unit, model: NewCodespaceModel = koinViewModel()) {
    val codespace by model.codespace.collectAsStateWithLifecycle()
    val options by model.options.collectAsStateWithLifecycle()
    val defaultBranch by model.defaultBranch.collectAsStateWithLifecycle()
    val asksForPermissions by model.asksForPermissions.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf<Picker?>(null) }
    val repo = codespace.repo
    val branch = codespace.branch ?: defaultBranch
    ShowMessages(model)
    FormPage(
        title = "New codespace",
        submitText = "Create",
        onSubmit = { model.create(onCreated) },
        onClose = onClose,
        canSubmit = repo != null && options != null && options?.error == null,
        submitting = NewCodespaceModel.CREATE in running,
    ) {
        options?.error?.let { Banner(it, variant = BannerVariant.Warning, title = "No codespaces here") }
        options?.billableOwner?.let { Banner("$it pays for the use of this codespace.") }
        FormField("Repository", required = true) {
            SelectField(repo?.toString(), "Select a repository", { picker = Picker.Repository }, icon = Octicons.Repo16)
        }
        FormField("Branch") {
            val placeholder = if (repo == null) "Select a repository first" else "Default branch"
            SelectField(branch, placeholder, { picker = Picker.Branch }, icon = Octicons.GitBranch16, enabled = repo != null)
        }
        EnvironmentFields(codespace, options, model)
        LifetimeFields(codespace, model)
        FormField("Name", hint = "GitHub makes one up if you leave this empty.") {
            TextInput(codespace.name, { name -> model.change { it.copy(name = name) } }, placeholder = "Name")
        }
    }
    when (picker) {
        Picker.Repository -> RepositoryPicker(null, model::selectRepository, { picker = null })
        Picker.Branch -> if (repo != null) BranchPicker(repo, branch, model::selectBranch, { picker = null })
        null -> Unit
    }
    if (asksForPermissions) {
        ConfirmDialog(
            title = "Create without extra access?",
            text = "The dev container of this repository asks for access to other repositories. You can only grant that on github.com. " +
                "Without it, parts of the setup may not work.",
            confirmText = "Create without access",
            onConfirm = { model.createWithoutPermissions(onCreated) },
            onDismiss = model::dismissPermissions,
        )
    }
}

@Composable
private fun EnvironmentFields(codespace: NewCodespace, options: CodespaceOptions?, model: NewCodespaceModel) {
    val hasRepository = codespace.repo != null
    val loading = hasRepository && options == null
    val devcontainers = options?.devcontainers.orEmpty()
    if (devcontainers.isNotEmpty()) {
        FormField("Dev container configuration") {
            MenuField(
                listOf(MenuOption<String?>(null, "Default")) + devcontainers.map { MenuOption(it.path, it.title, it.path) },
                codespace.devcontainer,
                { path -> model.change { it.copy(devcontainer = path) } },
                icon = Octicons.Container16,
            )
        }
    }
    FormField("Machine type") {
        val machines = options?.machines.orEmpty().map { MenuOption<String?>(it.name, it.displayName, "Prebuild ready".takeIf { _ -> it.hasPrebuild }) }
        MenuField(
            listOf(MenuOption<String?>(null, "Default")) + machines,
            codespace.machine,
            { machine -> model.change { it.copy(machine = machine) } },
            icon = Octicons.Cpu16,
            enabled = hasRepository && !loading,
            loading = loading,
        )
    }
    FormField("Region") {
        MenuField(
            listOf(MenuOption<Region?>(null, "Closest to you")) + Region.entries.map { MenuOption(it, it.title) },
            codespace.region,
            { region -> model.change { it.copy(region = region) } },
            icon = Octicons.Globe16,
        )
    }
}

@Composable
private fun LifetimeFields(codespace: NewCodespace, model: NewCodespaceModel) {
    FormField("Stop when idle for") {
        MenuField(
            listOf(MenuOption<Int?>(null, "Your default")) + TIMEOUTS.map { (minutes, title) -> MenuOption(minutes, title) },
            codespace.idleTimeoutMinutes,
            { minutes -> model.change { it.copy(idleTimeoutMinutes = minutes) } },
            icon = Octicons.Clock16,
        )
    }
    FormField("Delete when unused for") {
        MenuField(
            listOf(MenuOption<Int?>(null, "Your default")) + RETENTIONS.map { (days, title) -> MenuOption(days, title) },
            codespace.retentionDays,
            { days -> model.change { it.copy(retentionDays = days) } },
            icon = Octicons.Trash16,
        )
    }
}
