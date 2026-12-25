package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.DetailRow

private enum class SheetStep { Overview, Rename, Machine, Delete }

/** Everything about one codespace and what can be done with it. Those of others can only be stopped and deleted. */
@Composable
internal fun CodespaceSheet(codespace: Codespace, model: CodespacesModel, isOwn: Boolean, onDismiss: () -> Unit) {
    var step by remember { mutableStateOf(SheetStep.Overview) }
    BottomSheet(onDismiss, codespace.title) {
        CodespaceNotices(codespace)
        if (isOwn) OpenButtons(codespace, model) else StopButton(codespace, model)
        CodespaceDetails(codespace)
        Divider(Modifier.padding(vertical = 8.dp))
        CodespaceActions(codespace, model, isOwn, onStep = { step = it }, onDismiss)
    }
    when (step) {
        SheetStep.Overview -> Unit
        SheetStep.Rename -> RenameDialog(codespace, { model.rename(codespace, it) }) { step = SheetStep.Overview }
        SheetStep.Machine -> MachinePicker(codespace, model) { step = SheetStep.Overview }
        SheetStep.Delete -> ConfirmDialog(
            title = "Delete ${codespace.title}?",
            text = codespace.changes?.let { "It has ${it.lowercase()}, which will be lost." } ?: "Everything in it is pushed to the repository.",
            confirmText = "Delete codespace",
            onConfirm = {
                onDismiss()
                model.delete(codespace)
            },
            onDismiss = { step = SheetStep.Overview },
            danger = true,
        )
    }
}

@Composable
private fun CodespaceNotices(codespace: Codespace) {
    val notices = listOfNotNull(codespace.pendingOperationDisabledReason, codespace.lastKnownStopNotice, codespace.idleTimeoutNotice)
    notices.forEach { Banner(it, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), BannerVariant.Warning) }
}

@Composable
private fun OpenButtons(codespace: Codespace, model: CodespacesModel) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        codespace.webUrl?.let { url ->
            Button(
                if (codespace.canStart) "Start and open in browser" else "Open in browser",
                { navigator.openInBrowser(url) },
                Modifier.fillMaxWidth(),
                variant = ButtonVariant.Primary,
                trailingIcon = Octicons.LinkExternal16,
            )
        }
        if (codespace.canStart) Button("Start", { model.start(codespace) }, Modifier.fillMaxWidth(), leadingIcon = Octicons.Play16)
        StopOrProgress(codespace, model)
    }
}

@Composable
private fun StopButton(codespace: Codespace, model: CodespacesModel) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { StopOrProgress(codespace, model) }

@Composable
private fun StopOrProgress(codespace: Codespace, model: CodespacesModel) {
    when {
        codespace.canStop -> Button("Stop", { model.stop(codespace) }, Modifier.fillMaxWidth(), leadingIcon = Octicons.SquareFill16)
        codespace.isChanging -> Button("${codespace.state.title}…", {}, Modifier.fillMaxWidth(), loading = true, enabled = false)
    }
}

@Composable
private fun CodespaceDetails(codespace: Codespace) {
    val navigator = LocalNavigator.current
    DetailRow("State") { Row(verticalAlignment = Alignment.CenterVertically) { CodespaceStateLabel(codespace) } }
    codespace.repo?.let { repo ->
        val branch = codespace.gitStatus.ref
        ActionListItem(
            "$repo",
            icon = Octicons.Repo16,
            description = branch?.let { "On branch $it" },
            onClick = { navigator.navigate(Route.Tree(repo, branch)) },
        )
    }
    val git = codespace.gitStatus
    val distance = listOfNotNull("${git.ahead} ahead".takeIf { git.ahead > 0 }, "${git.behind} behind".takeIf { git.behind > 0 })
    (listOfNotNull(codespace.changes) + distance).ifEmpty { null }?.let { DetailRow("Changes") { Text(it.joinToString(" · ")) } }
    codespace.machine?.let { DetailRow("Machine") { Text(it.displayName) } }
    codespace.devcontainerPath?.let { DetailRow("Dev container") { Text(it, style = PrimerTheme.typography.codeInline) } }
    codespace.location?.let { DetailRow("Region") { Text(locationTitle(it)) } }
    DetailRow("Last used") { Text(codespace.lastUsedAt?.relativeTime() ?: "Never") }
    codespace.idleTimeoutMinutes?.let { DetailRow("Stops by itself") { Text("After $it minutes without activity") } }
    codespace.retentionExpiresAt?.let { DetailRow("Deleted by GitHub") { Text("On ${it.formatDate()} unless you use it before") } }
    codespace.billableOwner?.let { DetailRow("Paid for by") { Text(it.login) } }
}

@Composable
private fun CodespaceActions(
    codespace: Codespace,
    model: CodespacesModel,
    isOwn: Boolean,
    onStep: (SheetStep) -> Unit,
    onDismiss: () -> Unit,
) {
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    val exporting = CodespacesModel.exportKey(codespace) in running
    if (isOwn) {
        ActionListItem("Rename", icon = Octicons.Pencil16, onClick = { onStep(SheetStep.Rename) })
        ActionListItem("Change machine type", icon = Octicons.Cpu16, onClick = { onStep(SheetStep.Machine) })
        if (codespace.hasUnsavedWork && codespace.repo != null) {
            ActionListItem(
                "Export changes to a branch",
                icon = Octicons.GitBranch16,
                description = if (exporting) "Exporting…" else "Pushes everything, to a fork if you can't push here",
                enabled = !exporting,
                onClick = {
                    model.export(codespace) { branch ->
                        model.showMessage("Exported to the branch $branch")
                        onDismiss()
                        codespace.repo?.let { navigator.navigate(Route.Branches(it)) }
                    }
                },
            ) { if (exporting) Spinner(size = 16.dp) }
        }
    }
    ActionListItem("Delete", icon = Octicons.Trash16, danger = true, onClick = { onStep(SheetStep.Delete) })
}

@Composable
private fun RenameDialog(codespace: Codespace, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(codespace.title) }
    val submit = {
        onRename(name.trim())
        onDismiss()
    }
    PrimerDialog(
        title = "Rename codespace",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button("Rename", submit, variant = ButtonVariant.Primary, enabled = name.isNotBlank() && name.trim() != codespace.title)
        },
    ) { TextInput(name, { name = it }, placeholder = "Name", onSubmit = { if (name.isNotBlank()) submit() }) }
}

@Composable
private fun MachinePicker(codespace: Codespace, model: CodespacesModel, onDismiss: () -> Unit) {
    val machines by produceState<List<Machine>?>(null, codespace.name) {
        value = try {
            model.machines(codespace)
        } catch (e: GitHubException) {
            model.showMessage(e.message)
            onDismiss()
            null
        }
    }
    val current = machines.orEmpty().firstOrNull { it.name == codespace.machine?.name }
    SelectPanel(
        title = "Machine type",
        items = machines.orEmpty(),
        selected = setOfNotNull(current),
        onApply = { chosen -> chosen.firstOrNull()?.takeIf { it != current }?.let { model.changeMachine(codespace, it) } },
        onDismiss = onDismiss,
        searchText = Machine::displayName,
        multiSelect = false,
        loading = machines == null,
        emptyText = "No other machines are available",
    ) { Text(it.displayName) }
}
