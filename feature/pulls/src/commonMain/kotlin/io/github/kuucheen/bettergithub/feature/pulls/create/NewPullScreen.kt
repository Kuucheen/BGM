package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffSummary
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectRow
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import java.nio.file.Files
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class NewPullTab { Details, Commits, Files }

/** Opens a pull request: choose two branches, look at the changes, and describe them. */
@Composable
fun NewPullScreen(route: Route.NewPull, model: NewPullModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val state by model.page.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(NewPullTab.Details) }
    val page = state.valueOrNull
    val comparison = page?.comparison
    ShowMessages(model)
    Column {
        TopBar("Open a pull request", subtitle = "${page?.base?.own?.repo ?: route.repo}", onBack = navigator::back, divider = false) {
            if (page?.canCreate == true) {
                Button(
                    text = if (model.draft.isDraft) "Create draft" else "Create",
                    onClick = { model.create(page) { navigator.replace(Route.Pull(it.repo, it.number)) } },
                    modifier = Modifier.padding(horizontal = 8.dp),
                    variant = ButtonVariant.Primary,
                    enabled = model.draft.title.isNotBlank(),
                    loading = NewPullModel.CREATE in running,
                )
            }
        }
        if (comparison != null && comparison.commitCount > 0) {
            val tabs = listOf(
                NavTab("Details", Octicons.GitPullRequest16),
                NavTab("Commits", Octicons.GitCommit16, comparison.commitCount),
                NavTab("Files changed", Octicons.FileDiff16, comparison.files.size),
            )
            UnderlineNav(tabs, tab.ordinal, { tab = NewPullTab.entries[it] })
        } else {
            Divider()
        }
        LoadContent(model.page, Modifier.weight(1f)) { loaded ->
            val head = loaded.head
            when {
                tab == NewPullTab.Details || comparison == null || head == null -> NewPullDetails(loaded, model)
                tab == NewPullTab.Commits -> CommitPreview(comparison, head.repo)
                else -> FilePreview(comparison, loaded.baseSide, head)
            }
        }
    }
}

@Composable
private fun NewPullDetails(page: NewPullPage, model: NewPullModel) {
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))
            .verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(20.dp),
    ) {
        SidePickers(page, model)
        val comparison = page.comparison
        when {
            page.head == null -> Blankslate(
                "Choose a branch to compare",
                description = "Pick the branch with your changes to see what a pull request would contain.",
                icon = Octicons.GitCompare24,
            )
            page.head == page.baseSide -> Blankslate(
                "Compare different branches",
                description = "The branches are the same. Choose another one to open a pull request.",
                icon = Octicons.GitCompare24,
            )
            page.problem != null -> Banner(page.problem, variant = BannerVariant.Warning)
            comparison == null -> SkeletonList(rows = 4)
            comparison.existing != null -> BorderBox(
                header = { Text("There is already a pull request for these branches", style = PrimerTheme.typography.titleSmall) },
            ) {
                LinkedSubjectRow(comparison.existing, page.base.own.repo, Modifier.padding(horizontal = 12.dp))
            }
            comparison.commitCount == 0 -> Blankslate(
                "There isn't anything to compare",
                description = "${page.baseBranch} is up to date with all commits from ${page.head.branch}.",
                icon = Octicons.GitCompare24,
            )
            else -> PullForm(page, comparison, model)
        }
    }
}

@Composable
private fun PullForm(page: NewPullPage, comparison: PullComparison, model: NewPullModel) {
    val draft = model.draft
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        DiffSummary(comparison.files.size, comparison.files.sumOf { it.additions }, comparison.files.sumOf { it.deletions })
    }
    FormField("Add a title", required = true) {
        TextInput(draft.title, draft::changeTitle, placeholder = "Title", maxLines = 4)
    }
    FormField("Add a description") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page.base.templates.size > 1) {
                ActionMenu(page.base.templates.map { MenuItem(it.name, Octicons.File16) { model.useTemplate(it) } }) { open ->
                    Button("Choose a template", open, trailingIcon = Octicons.TriangleDown16)
                }
            }
            MarkdownEditor(
                draft.body,
                draft::changeBody,
                placeholder = "Add your description here…",
                repo = page.base.own.repo,
                minLines = 8,
            )
        }
    }
    if (page.base.canTriage) ExtrasCard(page.base, draft.extras) { draft.extras = it }
    BorderBox {
        SwitchRow(
            "Create as draft",
            draft.isDraft,
            { draft.isDraft = it },
            description = "It can't be merged until you mark it as ready for review.",
        )
        if (page.head?.repo != page.base.own.repo) {
            Divider()
            SwitchRow(
                "Allow edits by maintainers",
                draft.maintainersCanPush,
                { draft.maintainersCanPush = it },
                description = "People who can merge may push to your branch.",
            )
        }
    }
}
