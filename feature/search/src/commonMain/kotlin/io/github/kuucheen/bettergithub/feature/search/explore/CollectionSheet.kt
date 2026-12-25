package io.github.kuucheen.bettergithub.feature.search.explore

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.search.RepositoryRow
import io.github.kuucheen.bettergithub.feature.search.graphql.SearchRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.search.results.RepositoryResult
import io.github.kuucheen.bettergithub.feature.search.results.StarringModel
import io.github.kuucheen.bettergithub.feature.search.results.replacing
import io.github.kuucheen.bettergithub.feature.search.results.toResult
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Loads the [repos] of a collection, which itself only contains their names. */
class CollectionModel(private val repos: List<RepoId>, github: GitHubClient) : StarringModel(github) {
    val repositories: Loader<List<RepositoryResult>> = loader {
        if (repos.isEmpty()) return@loader flowOf(Cached(emptyList(), isFresh = true))
        val search = repos.joinToString(" ", postfix = " fork:true") { "repo:$it" }
        github.cachedQuery(SearchRepositoriesQuery(search, MAX_REPOSITORIES, null)).map { response ->
            Cached(response.value.search.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toResult() }.inOrderOf(repos), response.isFresh)
        }
    }

    override fun replace(repository: RepositoryResult) = repositories.update { it.replacing(repository) }

    private fun List<RepositoryResult>.inOrderOf(repos: List<RepoId>): List<RepositoryResult> {
        val positions = repos.withIndex().associate { (index, repo) -> "$repo".lowercase() to index }
        // Renamed repositories are found by their old name, but have a different one here.
        return sortedBy { positions["${it.summary.repo}".lowercase()] ?: Int.MAX_VALUE }
    }

    private companion object {
        const val MAX_REPOSITORIES = 100
    }
}

@Composable
internal fun CollectionSheet(
    collection: RepositoryCollection,
    onDismiss: () -> Unit,
    model: CollectionModel = koinViewModel(key = "collection:${collection.name}") { parametersOf(collection.repositories) },
) {
    val navigator = LocalNavigator.current
    val state by model.repositories.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    BottomSheet(onDismiss, title = collection.title, scrollable = false) {
        LazyColumn(Modifier.fillMaxHeight(0.85f)) {
            if (collection.description.isNotEmpty()) {
                item(key = "description") {
                    Text(collection.description, Modifier.padding(16.dp), color = PrimerTheme.colors.foreground.muted)
                    Divider()
                }
            }
            when (val current = state) {
                is LoadState.Loading -> item(key = "loading") { SkeletonList(rows = 6) }
                is LoadState.Failed -> item(key = "error") { ErrorState(current.error, model.repositories::refresh) }
                is LoadState.Loaded -> items(current.value, key = { it.id }) {
                    RepositoryRow(it, model)
                    Divider()
                }
            }
            items(collection.links, key = { it }) { link ->
                ActionListItem(link.substringAfter("://"), icon = Octicons.Link16, onClick = { navigator.openUrl(link) })
                Divider()
            }
        }
    }
}
