package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The `main ▾` button that switches to another branch or tag. [ref] is null while the default branch isn't known yet. */
@Composable
fun RefButton(repo: RepoId, ref: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var picking by remember { mutableStateOf(false) }
    Button(
        text = ref?.let(::shortRef) ?: "Branch",
        onClick = { picking = true },
        modifier = modifier.widthIn(max = 200.dp),
        size = ButtonSize.Small,
        leadingIcon = if (ref != null && isSha(ref)) Octicons.GitCommit16 else Octicons.GitBranch16,
        trailingIcon = Octicons.TriangleDown16,
    )
    if (picking) RefPickerSheet(repo, ref, onSelect, onDismiss = { picking = false })
}

/** The sheet behind [RefButton]. With [canCreate], names that don't exist yet can be created as a branch of [selected]. */
@Composable
fun RefPickerSheet(
    repo: RepoId,
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Switch branches/tags",
    canCreate: Boolean = true,
    header: (@Composable () -> Unit)? = null,
) {
    val model = koinViewModel<RefPickerModel>(key = "refs:$repo") { parametersOf(repo) }
    val query by model.query.collectAsStateWithLifecycle()
    val branches by model.branches.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(RefKind.Branch) }
    val mayCreate = canCreate && rememberRepoHeader(repo)?.canWrite == true
    val newName = suggestBranchName(query)
    val select = { ref: String ->
        onDismiss()
        if (ref != selected) onSelect(ref)
    }
    ShowMessages(model)
    LaunchedEffect(Unit) { model.query.value = "" }
    BottomSheet(onDismiss, title, scrollable = false) {
        header?.invoke()
        SearchInput(
            query,
            { model.query.value = it },
            Modifier.padding(16.dp),
            placeholder = if (kind == RefKind.Tag) "Find a tag" else if (mayCreate) "Find or create a branch…" else "Find a branch…",
        )
        UnderlineNav(
            tabs = RefKind.entries.map { NavTab(it.title) },
            selectedIndex = kind.ordinal,
            onSelect = { kind = RefKind.entries[it] },
            background = PrimerTheme.colors.component.overlayBg,
        )
        RefList(model, kind, selected, select)
        val isNew = !branches.loading && newName.isNotEmpty() && newName !in branches.items
        if (kind == RefKind.Branch && mayCreate && isNew) {
            Divider()
            CreateBranchRow(newName, selected, loading = "create" in running) { model.createBranch(newName, selected, select) }
        }
        Divider()
        ViewAllRow(repo, kind, onDismiss)
    }
}

@Composable
private fun RefList(model: RefPickerModel, kind: RefKind, selected: String?, onSelect: (String) -> Unit) {
    val pager = model.pagerOf(kind)
    val state by pager.state.collectAsStateWithLifecycle()
    val defaultBranch by model.defaultBranch.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LoadMoreEffect(listState, pager)
    // A fixed height keeps the sheet from jumping while typing.
    LazyColumn(Modifier.fillMaxWidth().height(320.dp), listState) {
        pagedItems(
            state = state,
            onRetry = pager::retry,
            key = { it },
            dividers = false,
            placeholder = { Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { Spinner(size = 24.dp) } },
            empty = { Text("Nothing to show", Modifier.padding(24.dp), color = PrimerTheme.colors.foreground.muted) },
        ) { name ->
            RefRow(name, isSelected = name == selected, isDefault = kind == RefKind.Branch && name == defaultBranch) { onSelect(name) }
        }
    }
}

@Composable
private fun RefRow(name: String, isSelected: Boolean, isDefault: Boolean, onClick: () -> Unit) {
    ActionListItem(
        onClick = onClick,
        leading = { Box(Modifier.widthIn(min = 16.dp)) { if (isSelected) Octicon(Octicons.Check16, "Current") } },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (isDefault) Label("default", variant = LabelVariant.Muted)
        }
    }
}

@Composable
private fun CreateBranchRow(name: String, from: String?, loading: Boolean, onClick: () -> Unit) {
    val problem = branchNameProblem(name)
    ActionListItem(
        onClick = onClick,
        enabled = problem == null && !loading,
        leading = { if (loading) Spinner(size = 16.dp) else Octicon(Octicons.GitBranch16, null) },
    ) {
        Column {
            Text(
                buildAnnotatedString {
                    append("Create branch ")
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(name) }
                    if (from != null) append(" from ${shortRef(from)}")
                },
            )
            if (problem != null) Text(problem, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.danger)
        }
    }
}

@Composable
private fun ViewAllRow(repo: RepoId, kind: RefKind, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    ActionListItem(
        text = if (kind == RefKind.Branch) "View all branches" else "View all tags",
        onClick = {
            onDismiss()
            navigator.navigate(if (kind == RefKind.Branch) Route.Branches(repo) else Route.Tags(repo))
        },
        trailing = { Octicon(Octicons.ChevronRight16, null, tint = PrimerTheme.colors.foreground.muted) },
    )
}
