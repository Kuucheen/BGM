package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun IssuesScreen(repo: RepoId, search: String?) {
    val start = remember(repo, search) { IssueListStart(repo, search?.let(IssueQuery::parse) ?: IssueQuery.Default) }
    val model = koinViewModel<IssueListModel> { parametersOf(start) }
    val navigator = LocalNavigator.current
    val query by model.query.collectAsStateWithLifecycle()
    val counts by model.counts.collectAsStateWithLifecycle()
    val overview by model.overview.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    RepoScaffold(
        repo = repo,
        tab = RepoTab.Issues,
        menu = listOf(
            MenuItem("Labels", Octicons.Tag16) { navigator.navigate(Route.Labels(repo)) },
            MenuItem("Milestones", Octicons.Milestone16) { navigator.navigate(Route.Milestones(repo)) },
        ),
        actions = {
            if (overview.valueOrNull?.canCreate == true) {
                IconButton(Octicons.Plus24, "New issue", { navigator.navigate(Route.NewIssue(repo)) })
            }
        },
    ) {
        IssueList(model, showRepo = false) {
            item(key = "search") { IssueSearchField(model) }
            item(key = "filters") { RepoFilterBar(repo, query, model::filter) }
            val pinned = overview.valueOrNull?.pinned.orEmpty()
            if (pinned.isNotEmpty() && query == IssueQuery.Default) {
                item(key = "pinned") { PinnedIssues(pinned, { navigator.navigate(it.subject.route) }, Modifier.padding(bottom = 8.dp)) }
            }
            item(key = "state") {
                IssueStateRow(query, counts, model::filter)
                Divider()
            }
        }
    }
}
