package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectOwner

/** Asks for a repository: those linked to the project first, then what the user searches for among those of [owner]. */
@Composable
internal fun RepositoryPicker(
    title: String,
    owner: ProjectOwner,
    linked: List<LinkedRepo>,
    onSelect: (LinkedRepo) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val found = rememberSearch(query, owner.login) { text -> findRepositories("${owner.searchScope} fork:true $text".trim()) }
    val matching = linked.filter { "${it.repo}".contains(query.trim(), ignoreCase = true) }
    SelectPanel(
        title = title,
        items = (matching + found.items).distinctBy { it.id },
        selected = emptySet(),
        onApply = { repos -> repos.firstOrNull()?.let(onSelect) },
        onDismiss = onDismiss,
        searchText = { "${it.repo}" },
        multiSelect = false,
        loading = found.loading && matching.isEmpty(),
        placeholder = "Search repositories",
        emptyText = found.error ?: "No repositories match",
        onSearch = { query = it },
    ) { repo ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(Octicons.Repo16, null, tint = PrimerTheme.colors.foreground.muted)
            Text("${repo.repo}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Limits a search on GitHub to what belongs to this owner. */
internal val ProjectOwner.searchScope: String get() = if (isOrg) "org:$login" else "user:$login"

private suspend fun GitHubClient.findRepositories(query: String): List<LinkedRepo> =
    query(FindRepositoriesQuery(query)).search.nodes.orEmpty().mapNotNull { node ->
        node?.onRepository?.let { LinkedRepo(it.id, RepoId(it.owner.login, it.name)) }
    }
