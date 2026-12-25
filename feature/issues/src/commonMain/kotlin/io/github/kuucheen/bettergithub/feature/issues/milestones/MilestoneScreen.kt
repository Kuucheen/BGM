package io.github.kuucheen.bettergithub.feature.issues.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.issues.OpenClosedTabs
import io.github.kuucheen.bettergithub.feature.issues.list.IssueRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun MilestoneScreen(repo: RepoId, number: Int, model: MilestoneModel = koinViewModel { parametersOf(MilestoneStart(repo, number)) }) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    val state by model.milestone.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    val askToDelete = rememberMilestoneDeletion { model.delete(onDone = navigator::back) }
    val milestone = state.valueOrNull
    ShowMessages(model)
    Column {
        TopBar("Milestone", subtitle = "$repo", onBack = navigator::back) {
            if (milestone != null) {
                val changes = milestoneMenu(milestone, { editing = true }, model::setClosed, { askToDelete(milestone) })
                    .takeIf { header?.canTriage == true }
                val links = listOf(
                    MenuItem("Share", Octicons.ShareAndroid16, startsGroup = changes != null) { navigator.share(milestone.url) },
                    MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(milestone.url) },
                )
                ActionMenu(changes.orEmpty() + links) { KebabButton(it) }
            }
        }
        LoadContent(model.milestone, Modifier.weight(1f)) { MilestoneIssues(it, repo, model) }
    }
    if (editing && milestone != null) {
        MilestoneEditor(milestone, MilestoneModel.SAVE in running, { input -> model.edit(input) { editing = false } }, { editing = false })
    }
}

@Composable
private fun MilestoneIssues(milestone: Milestone, repo: RepoId, model: MilestoneModel) {
    val navigator = LocalNavigator.current
    val showsOpen by model.showsOpen.collectAsStateWithLifecycle()
    PagedList(
        pager = model.issues,
        key = { it.id },
        header = {
            item(key = "milestone") { MilestoneHeader(milestone, repo) }
            item(key = "state") {
                OpenClosedTabs(showsOpen, milestone.openCount, milestone.closedCount, model::show, Modifier.padding(horizontal = 16.dp))
                Divider()
            }
        },
        empty = {
            Blankslate(
                if (showsOpen) "No open issues" else "No closed issues",
                description = "Add issues and pull requests to this milestone to see them here.",
                icon = Octicons.Milestone24,
            )
        },
    ) { issue -> IssueRow(issue, onClick = { navigator.navigate(issue.subject.route) }, onLongClick = null, showRepo = false) }
}

@Composable
private fun MilestoneHeader(milestone: Milestone, repo: RepoId) {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SelectionContainer { Text(milestone.title.trim(), style = PrimerTheme.typography.titleLarge) }
        MilestoneDates(milestone)
        MilestoneProgress(milestone)
        if (milestone.descriptionHtml.isNotBlank()) GitHubHtml(milestone.descriptionHtml, repo = repo, compact = true)
    }
}
