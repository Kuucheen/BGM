package io.github.kuucheen.bettergithub.feature.code.branches

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.RepoHeader
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.code.shared.RefButton
import io.github.kuucheen.bettergithub.feature.code.shared.branchNameProblem
import io.github.kuucheen.bettergithub.feature.code.shared.suggestBranchName
import kotlin.time.Clock
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private sealed interface BranchDialog {
    data object Create : BranchDialog

    data class Rename(val branch: Branch) : BranchDialog

    data class MakeDefault(val branch: Branch) : BranchDialog
    data class Delete(val branch: Branch, val pull: PullOfBranch) : BranchDialog
}

@Composable
fun BranchesScreen(repo: RepoId, model: BranchesModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val state by model.list.state.collectAsStateWithLifecycle()
    val header = rememberRepoHeader(repo)
    var dialog by remember { mutableStateOf<BranchDialog?>(null) }
    ShowMessages(model)
    Column {
        TopBar(
            title = "Branches",
            subtitle = "$repo",
            onBack = navigator::back,
            actions = { if (header?.canWrite == true) IconButton(Octicons.Plus24, "New branch", { dialog = BranchDialog.Create }) },
        )
        LoadContent(model.list) { list -> BranchListContent(repo, list, model, header) { dialog = it } }
    }
    BranchDialogs(repo, model, state.valueOrNull, dialog) { dialog = null }
}

@Composable
private fun BranchListContent(repo: RepoId, list: BranchList, model: BranchesModel, header: RepoHeader?, onDialog: (BranchDialog) -> Unit) {
    val search by model.search.collectAsStateWithLifecycle()
    val details by model.details.values.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(BranchTab.Active) }
    val visible = remember(list, tab, search) { list.of(tab, search, Clock.System.now()) }
    Column {
        SearchInput(search, { model.search.value = it }, Modifier.padding(16.dp), placeholder = "Search branches…")
        UnderlineNav(BranchTab.entries.map { NavTab(it.title) }, tab.ordinal, { tab = BranchTab.entries[it] })
        LazyColumn(Modifier.fillMaxSize()) {
            items(visible, key = { it.id }) { branch ->
                LaunchedEffect(branch.id) { model.details.request(branch.id) }
                BranchRow(repo, branch, list.defaultBranch, details[branch.id], header, model, "change:${branch.id}" in running, onDialog)
                Divider()
            }
            if (visible.isEmpty()) item { Blankslate("No branches", description = emptyText(tab, search), icon = Octicons.GitBranch24) }
            if (list.next != null) {
                item { MoreBranches(list, loading = "more" in running, onLoad = { model.loadMore() }) }
            }
        }
    }
}

private fun emptyText(tab: BranchTab, search: String) = when {
    search.isNotBlank() -> "No branches match “${search.trim()}”."
    tab == BranchTab.Yours -> "You haven't pushed any branches to this repository."
    tab == BranchTab.Stale -> "All branches were changed in the last three months."
    else -> "There aren't any branches here."
}

@Composable
private fun MoreBranches(list: BranchList, loading: Boolean, onLoad: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Text(
            "${formatNumber(list.branches.size)} of ${formatNumber(list.total)} branches are loaded. Search to find any of the others.",
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
            textAlign = TextAlign.Center,
        )
        Button("Load more", onLoad, loading = loading)
    }
}

@Composable
private fun BranchRow(
    repo: RepoId,
    branch: Branch,
    defaultBranch: String?,
    details: BranchDetails?,
    header: RepoHeader?,
    model: BranchesModel,
    changing: Boolean,
    onDialog: (BranchDialog) -> Unit,
) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    val isDefault = branch.name == defaultBranch
    ActionListItem(
        onClick = if (branch.isDeleted) null else ({ navigator.navigate(Route.Tree(repo, branch.name)) }),
        verticalAlignment = Alignment.Top,
        trailing = {
            when {
                changing -> Spinner(size = 20.dp)
                branch.isDeleted -> Button("Restore", { model.restore(branch) }, size = ButtonSize.Small)
                else -> ActionMenu(branchMenu(repo, branch, defaultBranch, details?.pull, header, model, onDialog)) { open -> KebabButton(open) }
            }
        },
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            BranchName(branch.name)
            if (isDefault) Label("Default")
            if (details?.isProtected == true) Octicon(Octicons.ShieldLock16, "Protected", tint = colors.foreground.muted)
            details?.checks?.let { CheckIcon(it) }
        }
        Spacer(Modifier.height(6.dp))
        if (branch.isDeleted) {
            Text("Deleted just now", style = PrimerTheme.typography.caption, color = colors.foreground.danger)
        } else {
            BranchFacts(branch, details.takeIf { !isDefault })
        }
        details?.pull?.let { pull ->
            Row(
                Modifier.clickable { navigator.navigate(Route.Pull(repo, pull.number)) }.heightIn(min = 36.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                StateIcon(pull.state)
                Text("#${pull.number}", style = PrimerTheme.typography.bodySmall, color = colors.foreground.muted)
                Text(titleText(pull.title), style = PrimerTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun BranchFacts(branch: Branch, details: BranchDetails?) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        branch.author?.let { Avatar(it.avatarUrl, null, size = 16.dp) }
        Text(
            listOfNotNull(branch.author?.displayName, branch.date?.let { "updated ${it.relativeTime()}" }).joinToString(" "),
            Modifier.weight(1f, fill = false),
            style = PrimerTheme.typography.caption,
            color = muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (details != null) {
            IconText(
                formatNumber(details.behind),
                Octicons.ArrowDown16,
                Modifier.semantics { contentDescription = "${details.behind} behind" },
            )
            IconText(formatNumber(details.ahead), Octicons.ArrowUp16, Modifier.semantics { contentDescription = "${details.ahead} ahead" })
        }
    }
}

@Composable
private fun branchMenu(
    repo: RepoId,
    branch: Branch,
    defaultBranch: String?,
    pull: PullOfBranch?,
    header: RepoHeader?,
    model: BranchesModel,
    onDialog: (BranchDialog) -> Unit,
): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val isDefault = branch.name == defaultBranch
    val mayRename = if (isDefault) header?.canAdminister == true else header?.canWrite == true
    return listOfNotNull(
        MenuItem("View commits", Octicons.History16) { navigator.navigate(Route.Commits(repo, branch.name)) },
        if (isDefault) null else MenuItem(
            "Compare",
            Octicons.GitCompare16,
        ) { navigator.navigate(Route.Compare(repo, defaultBranch, branch.name)) },
        MenuItem("Copy branch name", Octicons.Copy16) { copy(branch.name, "Copied the branch name") },
        navigator.webUrl(Route.Tree(repo, branch.name))?.let { MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(it) } },
        if (mayRename) MenuItem("Rename branch", Octicons.Pencil16, startsGroup = true) { onDialog(BranchDialog.Rename(branch)) } else null,
        if (!isDefault && header?.canAdminister == true) {
            MenuItem("Make default", Octicons.ArrowSwitch16) { onDialog(BranchDialog.MakeDefault(branch)) }
        } else {
            null
        },
        if (!isDefault && header?.canWrite == true && branch.mayBeDeleted) {
            MenuItem("Delete branch", Octicons.Trash16, danger = true, startsGroup = true) {
                // Without a pull request that would be closed there is no question, because the entry stays and offers to restore the branch.
                if (pull == null || pull.isFinished) model.delete(branch) else onDialog(BranchDialog.Delete(branch, pull))
            }
        } else {
            null
        },
    )
}

@Composable
private fun BranchDialogs(repo: RepoId, model: BranchesModel, list: BranchList?, dialog: BranchDialog?, onDismiss: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    when (dialog) {
        null -> Unit
        BranchDialog.Create -> {
            var source by remember { mutableStateOf(list?.defaultBranch) }
            BranchNameDialog(
                "Create a branch",
                "",
                "Create new branch",
                "create" in running,
                { model.create(it, source, onDismiss) },
                onDismiss,
            ) {
                FormField("Source") { RefButton(repo, source, { source = it }) }
            }
        }
        is BranchDialog.Rename -> BranchNameDialog("Rename this branch", dialog.branch.name, "Rename branch", loading = false, onConfirm = {
            onDismiss()
            model.rename(dialog.branch, it)
        }, onDismiss = onDismiss) {
            Text(
                "Open pull requests and branch protection rules follow the new name. Everybody has to update their local clones.",
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
        is BranchDialog.Delete -> ConfirmDialog(
            title = "Delete branch?",
            text = "Pull request #${dialog.pull.number} is still open and will be closed when ${dialog.branch.name} is deleted.",
            confirmText = "Delete",
            onConfirm = { model.delete(dialog.branch) },
            onDismiss = onDismiss,
            danger = true,
        )
        is BranchDialog.MakeDefault -> ConfirmDialog(
            title = "Change default branch",
            text = "Changing the default branch to ${dialog.branch.name} can have unintended consequences " +
                "that affect new pull requests and clones.",
            confirmText = "I understand, update the default branch",
            onConfirm = { model.makeDefault(dialog.branch) },
            onDismiss = onDismiss,
            danger = true,
        )
    }
}

@Composable
private fun BranchNameDialog(
    title: String,
    initial: String,
    confirmText: String,
    loading: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: @Composable () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    val name = suggestBranchName(text)
    val problem = branchNameProblem(name)
    PrimerDialog(title, onDismiss, buttons = {
        Button("Cancel", onDismiss)
        Button(
            confirmText,
            { onConfirm(name) },
            variant = ButtonVariant.Primary,
            enabled = problem == null && name != initial,
            loading = loading,
        )
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FormField(
                "Branch name",
                error = problem.takeIf { text.isNotEmpty() },
                hint = if (name != text && problem == null) "Your branch will be called $name" else null,
            ) { TextInput(text, { text = it }, monospace = true, isError = text.isNotEmpty() && problem != null) }
            extra()
        }
    }
}
