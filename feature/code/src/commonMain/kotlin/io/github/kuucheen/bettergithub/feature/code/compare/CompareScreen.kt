package io.github.kuucheen.bettergithub.feature.code.compare

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Repository
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.diff.CountingScope
import io.github.kuucheen.bettergithub.feature.code.diff.DiffHeader
import io.github.kuucheen.bettergithub.feature.code.diff.rememberDiffFilesState
import io.github.kuucheen.bettergithub.feature.code.history.CommitListItem
import io.github.kuucheen.bettergithub.feature.code.shared.RefPickerSheet
import io.github.kuucheen.bettergithub.feature.code.shared.isSha
import io.github.kuucheen.bettergithub.feature.code.shared.shortRef
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun CompareScreen(route: Route.Compare, model: CompareModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val repo = route.repo
    ShowMessages(model)
    Column {
        TopBar(
            title = "Compare changes",
            subtitle = "$repo",
            onBack = navigator::back,
            actions = {
                navigator.webUrl(route)?.let { url ->
                    val items = listOf(
                        MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) },
                        MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
                    )
                    ActionMenu(items) { open -> KebabButton(open) }
                }
            },
        )
        val sides by model.sides.collectAsStateWithLifecycle()
        sides?.let { (base, head) -> SidePickers(model, base, head) }
        Divider()
        LoadContent(model.comparison) { ComparisonContent(model, it) }
    }
}

/** Chooses both ends. The choice becomes a new route, so that it can be shared and survives leaving the screen. */
@Composable
private fun SidePickers(model: CompareModel, base: CompareSide, head: CompareSide) {
    val navigator = LocalNavigator.current
    val home = model.repo
    val show = { newBase: CompareSide, newHead: CompareSide ->
        navigator.replace(Route.Compare(home, newBase.nameIn(home), newHead.nameIn(home)))
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            SideButton("base", model, base) { show(it, head) }
            SideButton("compare", model, head) { show(base, it) }
        }
        IconButton(Octicons.ArrowSwitch16, "Swap", { show(head, base) }, iconSize = 16.dp)
    }
}

@Composable
private fun SideButton(label: String, model: CompareModel, side: CompareSide, onChange: (CompareSide) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    var pickingRepo by remember { mutableStateOf(false) }
    val name = if (side.repo == model.repo) side.ref else "${side.repo}: ${side.ref}"
    Button("$label: ${if (isSha(side.ref)) shortRef(side.ref) else name}", { picking = true }, trailingIcon = Octicons.TriangleDown16)
    if (picking) {
        RefPickerSheet(
            repo = side.repo,
            selected = side.ref,
            onSelect = { onChange(side.copy(ref = it)) },
            onDismiss = { picking = false },
            title = if (label == "base") "Choose a base ref" else "Choose a head ref",
            canCreate = false,
            header = {
                NavigationRow("Repository", Octicons.Repo16, {
                    picking = false
                    pickingRepo = true
                }, value = "${side.repo}")
            },
        )
    }
    if (pickingRepo) {
        RepositoryPanel(model, side.repo, onDismiss = { pickingRepo = false }) { fork ->
            if (fork != side.repo) model.findDefaultBranch(fork) { onChange(CompareSide(fork, it)) }
        }
    }
}

@Composable
private fun RepositoryPanel(model: CompareModel, selected: RepoId, onDismiss: () -> Unit, onSelect: (RepoId) -> Unit) {
    val state by model.network.state.collectAsStateWithLifecycle()
    SelectPanel(
        title = "Choose a repository",
        items = state.items,
        selected = setOf(selected),
        onApply = { chosen -> chosen.firstOrNull()?.let(onSelect) },
        onDismiss = onDismiss,
        searchText = { "$it" },
        multiSelect = false,
        loading = state.loading,
        placeholder = "Find a repository",
        footer = if (state.endReached) {
            null
        } else {
            { Button("Load more forks", model.network::loadMore, Modifier.fillMaxWidth(), loading = state.loading) }
        },
    ) { Text("$it", maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
}

@Composable
private fun ComparisonContent(model: CompareModel, comparison: Comparison) {
    var tab by rememberSaveable { mutableStateOf(0) }
    if (comparison.base == comparison.head) {
        return Blankslate(
            "Compare and review just about anything",
            description = "Choose different branches, tags or commits above.",
            icon = Octicons.GitCompare24,
        )
    }
    Column {
        ComparisonStatus(model.repo, comparison)
        if (comparison.ahead == 0) {
            Blankslate(
                "There isn't anything to compare",
                description = "${comparison.base.ref} is up to date with all commits from ${comparison.head.ref}. " +
                    "Try switching the base for your comparison.",
                icon = Octicons.GitCompare24,
            )
            return@Column
        }
        UnderlineNav(
            listOf(
                NavTab("Commits", Octicons.GitCommit16, comparison.commitCount),
                NavTab("Files changed", Octicons.FileDiff16, comparison.files.size),
            ),
            tab,
            { tab = it },
        )
        if (tab == 0) ComparedCommits(model, comparison) else ComparedFiles(comparison)
    }
}

@Composable
private fun ComparisonStatus(repo: RepoId, comparison: Comparison) {
    val navigator = LocalNavigator.current
    val pull = comparison.pull
    val canPropose = rememberRepoHeader(comparison.base.repo)?.isArchived == false && !isSha(comparison.head.ref)
    Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(
            "${plural(comparison.ahead, "commit")} ahead, ${formatNumber(comparison.behind)} behind",
            Modifier.weight(1f),
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
        )
        when {
            comparison.ahead == 0 -> Unit
            pull != null -> Button(
                "View #${pull.number}",
                { navigator.navigate(Route.Pull(comparison.base.repo, pull.number)) },
                leadingIcon = Octicons.GitPullRequest16,
            )
            canPropose -> Button(
                "Create pull request",
                {
                    val base = comparison.base
                    navigator.navigate(Route.NewPull(base.repo, base.ref, comparison.head.nameIn(base.repo)))
                },
                variant = ButtonVariant.Primary,
            )
        }
    }
}

@Composable
private fun ComparedCommits(model: CompareModel, comparison: Comparison) {
    PagedList(model.commits, key = { it.sha }) { CommitListItem(comparison.head.repo, it) }
}

@Composable
private fun ComparedFiles(comparison: Comparison) {
    val navigator = LocalNavigator.current
    val diff = rememberDiffFilesState()
    val files = comparison.files
    LazyColumn(Modifier.fillMaxSize(), diff.list) {
        val scope = CountingScope(this)
        scope.item(key = "summary") { DiffHeader(files, files.size, files.sumOf { it.additions }, files.sumOf { it.deletions }, diff) }
        if (files.size >= MOST_COMPARED_FILES) {
            scope.item(key = "limit") {
                Banner(
                    "GitHub only lists the first $MOST_COMPARED_FILES files of a comparison.",
                    Modifier.padding(16.dp),
                    BannerVariant.Warning,
                )
            }
        }
        diff.addFiles(scope, files) { file ->
            DiffFileOptions(
                collapsed = diff.isCollapsed(file),
                onToggleCollapsed = { diff.toggle(file) },
                onOpenFile = {
                    val side = if (file.change == FileChange.Deleted) comparison.base else comparison.head
                    navigator.navigate(Route.File(side.repo, side.ref, file.path))
                },
            )
        }
    }
}
