package io.github.kuucheen.bettergithub.feature.reposettings.branches

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.reposettings.CardScope
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** How far the options below a switch are indented. */
internal val NestedRow = Modifier.padding(start = 16.dp)

/** The required checks, and buttons to add ones that ran lately or any other by name. */
internal fun CardScope.statusChecks(checks: List<StatusCheck>, onChange: (List<StatusCheck>) -> Unit, repo: RepoId) {
    checks.forEach { check ->
        row {
            ActionListItem(
                NestedRow,
                trailing = { IconButton(Octicons.X16, "Remove ${check.context}", { onChange(checks - check) }, iconSize = 16.dp) },
            ) { CheckSummary(check) }
        }
    }
    row { AddChecks(checks, onChange, repo) }
}

@Composable
private fun AddChecks(checks: List<StatusCheck>, onChange: (List<StatusCheck>) -> Unit, repo: RepoId) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var typing by rememberSaveable { mutableStateOf(false) }
    Column {
        ActionListItem("Add checks", NestedRow, icon = Octicons.Plus16, onClick = { picking = true })
        ActionListItem("Add a check by name", NestedRow, icon = Octicons.Pencil16, onClick = { typing = true })
    }
    if (picking) CheckPicker(repo, checks, onChange) { picking = false }
    if (typing) {
        PromptDialog(
            "Require a status check", "Name of the check", "Add", { onChange(checks + StatusCheck(it)) }, { typing = false },
            hint = "Any app or person with write access will be able to report it.",
            isValid = { name -> checks.none { it.context == name } },
        )
    }
}

@Composable
private fun CheckPicker(
    repo: RepoId,
    checks: List<StatusCheck>,
    onChange: (List<StatusCheck>) -> Unit,
    model: RequirementsModel = koinViewModel { parametersOf(repo) },
    onDismiss: () -> Unit,
) {
    val available by model.available.state.collectAsStateWithLifecycle()
    SelectPanel(
        title = "Status checks",
        items = (available.valueOrNull?.checks.orEmpty() + checks).distinct(),
        selected = checks.toSet(),
        onApply = { onChange(it.toList()) },
        onDismiss = onDismiss,
        searchText = { it.context },
        loading = available is LoadState.Loading,
        emptyText = "No checks ran on the default branch lately",
    ) { CheckSummary(it) }
}

@Composable
private fun CheckSummary(check: StatusCheck) {
    Column {
        Text(check.context)
        MutedText(check.app?.name ?: "Any source")
    }
}

/** The environments that have to be deployed to before merging. */
@Composable
internal fun EnvironmentsRow(
    repo: RepoId,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    model: RequirementsModel = koinViewModel { parametersOf(repo) },
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val available by model.available.state.collectAsStateWithLifecycle()
    ActionListItem(
        "Environments", NestedRow,
        description = selected.joinToString().ifEmpty { "None selected" },
        icon = Octicons.Server16,
        onClick = { picking = true },
    )
    if (picking) {
        SelectPanel(
            title = "Environments",
            items = (available.valueOrNull?.environments.orEmpty() + selected).distinct(),
            selected = selected.toSet(),
            onApply = { onChange(it.toList()) },
            onDismiss = { picking = false },
            searchText = { it },
            loading = available is LoadState.Loading,
            emptyText = "This repository has no environments",
        ) { Text(it) }
    }
}
