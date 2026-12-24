package io.github.kuucheen.bettergithub.feature.social

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoRow
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.UserRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun PeopleScreen(repo: RepoId, kind: PeopleKind, model: PeopleModel = koinViewModel { parametersOf(repo, kind) }) {
    val navigator = LocalNavigator.current
    val state by model.people.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar(titleWithCount(kind.title, state.totalCount), subtitle = "$repo", onBack = navigator::back)
        PagedList(
            pager = model.people,
            key = { it.login },
            empty = {
                if ((state.totalCount ?: 0) > 0) {
                    Blankslate("This list is private", description = "GitHub only shows it to people who work on the repository.", icon = Octicons.Lock24)
                } else {
                    Blankslate("Nobody yet", icon = Octicons.People24)
                }
            },
        ) { UserRow(it) }
    }
}

@Composable
fun ForksScreen(repo: RepoId, model: ForksModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val state by model.forks.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column {
        TopBar(titleWithCount("Forks", state.totalCount), subtitle = "$repo", onBack = navigator::back)
        PagedList(
            pager = model.forks,
            key = { "${it.repo}" },
            empty = { Blankslate("No forks yet", icon = Octicons.RepoForked24) },
        ) { RepoRow(it) }
    }
}

private fun titleWithCount(title: String, count: Int?) = if (count == null) title else "$title (${formatNumber(count)})"
