package io.github.kuucheen.bettergithub.feature.repo.people

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.repo.overview.Contributor
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.seconds

/** Lines somebody added and deleted over the lifetime of a repository. */
data class CodeChanges(val additions: Int, val deletions: Int)

@Serializable
internal data class ContributorStats(val author: Author? = null, val weeks: List<Week> = emptyList()) {
    @Serializable
    data class Author(val login: String)

    @Serializable
    data class Week(val a: Int = 0, val d: Int = 0)
}

/** By login. Empty when GitHub doesn't count lines, which is the case for repositories with 10,000 commits or more. */
internal fun List<ContributorStats>.toChanges(): Map<String, CodeChanges> =
    mapNotNull { stats -> stats.author?.let { it.login to CodeChanges(
        stats.weeks.sumOf { week -> week.a }, stats.weeks.sumOf { week -> week.d },
    ) } }
        .filter { (_, changes) -> changes.additions > 0 || changes.deletions > 0 }
        .toMap()

class ContributorsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val contributors: Pager<Contributor> = pager(Contributor::login) { cursor ->
        github.getPage<Contributor>("/repos/$repo/contributors", cursor, perPage = 50)
    }

    val changes: Loader<Map<String, CodeChanges>> = freshLoader { loadStats().toChanges() }

    /** GitHub calculates the statistics when somebody asks, and answers without a list until they are ready. */
    private suspend fun loadStats(): List<ContributorStats> {
        repeat(ATTEMPTS) {
            val text = github.getText("/repos/$repo/stats/contributors", accept = GitHubClient.ACCEPT_JSON)
            if (text.startsWith('[')) return GitHubClient.json.decodeFromString(text)
            delay(3.seconds)
        }
        return emptyList()
    }

    private companion object {
        const val ATTEMPTS = 6
    }
}

@Composable
fun ContributorsScreen(repo: RepoId, model: ContributorsModel = koinViewModel(key = "contributors:$repo") { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val changes by model.changes.state.collectAsStateWithLifecycle()
    val web = navigator.webUrl(Route.Contributors(repo))
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Contributors", subtitle = "$repo", onBack = navigator::back) {
            val items = listOfNotNull(
                web?.let { MenuItem("View graphs in browser", Octicons.LinkExternal16) { navigator.openInBrowser(it) } },
            )
            ActionMenu(items) { open -> KebabButton(open) }
        }
        PagedList(
            model.contributors, Contributor::login, empty = { Blankslate("No contributors yet", icon = Octicons.People24) },
        ) { person ->
            ContributorRow(
                person, changes.valueOrNull?.get(person.login),
            ) { navigator.navigate(Route.Commits(repo, author = person.login)) }
        }
    }
}

@Composable
private fun ContributorRow(person: Contributor, changes: CodeChanges?, onClick: () -> Unit) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    ActionListItem(
        onClick = onClick,
        leading = { Avatar(person.avatarUrl, person.login, size = 40.dp, onClick = { navigator.navigate(Route.User(person.login)) }) },
        trailing = {
            if (changes != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text("${formatCount(changes.additions)} ++", style = PrimerTheme.typography.caption, color = colors.success)
                    Text("${formatCount(changes.deletions)} --", style = PrimerTheme.typography.caption, color = colors.danger)
                }
            }
        },
    ) {
        Text(person.login, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val unit = if (person.contributions == 1) "commit" else "commits"
        Text("${formatNumber(person.contributions)} $unit", style = PrimerTheme.typography.bodySmall, color = colors.muted)
    }
}
