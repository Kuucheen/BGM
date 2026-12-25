package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.home.graphql.FindRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.home.graphql.OwnRepositoriesQuery
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.koin.compose.viewmodel.koinViewModel

@Immutable
data class FoundRepos(val repos: List<RepoSummary> = emptyList(), val loading: Boolean = false, val error: GitHubException? = null)

/** Finds a repository by name: the user's own ones at once, all others as soon as the user pauses typing. */
class RepoFinderModel(private val github: GitHubClient) : ScreenModel() {
    private val own = loader { github.cachedQuery(OwnRepositoriesQuery()).map { Cached(it.value.toSummaries(), it.isFresh) } }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val attempt = MutableStateFlow(0)

    val found: StateFlow<FoundRepos> = combine(_query, attempt) { text, _ -> text }.flatMapLatest { text -> if (text.isBlank()) ownRepos() else search(text.trim()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, FoundRepos(loading = true))

    fun setQuery(text: String) {
        _query.value = text
    }

    fun retry() {
        own.refresh()
        attempt.update { it + 1 }
    }

    private fun ownRepos(): Flow<FoundRepos> = own.state.map { state ->
        when (state) {
            LoadState.Loading -> FoundRepos(loading = true)
            is LoadState.Failed -> FoundRepos(error = state.error)
            is LoadState.Loaded -> FoundRepos(state.value)
        }
    }

    private fun search(text: String): Flow<FoundRepos> = flow {
        val known = own.state.value.valueOrNull.orEmpty().filter { "${it.repo}".contains(text, ignoreCase = true) }
        emit(FoundRepos(known, loading = true))
        delay(TYPING_PAUSE)
        try {
            val matches = github.query(FindRepositoriesQuery("$text fork:true")).search.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toDetails()?.summary }
            emit(FoundRepos((known + matches).distinctBy { it.repo.key }))
        } catch (e: GitHubException) {
            emit(FoundRepos(known, error = e.takeIf { known.isEmpty() }))
        }
    }

    private companion object {
        val TYPING_PAUSE = 300.milliseconds
    }
}

private fun OwnRepositoriesQuery.Data.toSummaries() =
    viewer.repositories.nodes.orEmpty().mapNotNull { it?.repositoryInfo?.toDetails()?.summary }

/** Picks one repository, for example the one to open an issue in. */
@Composable
fun RepoPickerSheet(title: String, onPick: (RepoId) -> Unit, onDismiss: () -> Unit, model: RepoFinderModel = koinViewModel()) {
    val query by model.query.collectAsStateWithLifecycle()
    val found by model.found.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.setQuery("") }
    BottomSheet(onDismiss, title, scrollable = false) {
        SearchInput(query, model::setQuery, Modifier.padding(16.dp), placeholder = "Find a repository")
        Divider()
        LazyColumn(Modifier.fillMaxHeight(SHEET_HEIGHT)) {
            foundRepos(found, model::retry) { repo -> RepoNameRow(repo.repo, repo, onClick = { onPick(repo.repo) }) }
        }
    }
}

/** Orders, removes and adds favorite repositories. */
@Composable
fun FavoritesSheet(home: HomeModel, onDismiss: () -> Unit, finder: RepoFinderModel = koinViewModel()) {
    val query by finder.query.collectAsStateWithLifecycle()
    val found by finder.found.collectAsStateWithLifecycle()
    val favorites by home.favorites.collectAsStateWithLifecycle()
    val details by home.details.collectAsStateWithLifecycle()
    val favoriteKeys = favorites.map { it.key }.toSet()
    LaunchedEffect(finder) { finder.setQuery("") }
    BottomSheet(onDismiss, "Favorites", scrollable = false) {
        SearchInput(query, finder::setQuery, Modifier.padding(16.dp), placeholder = "Find a repository to add")
        Divider()
        LazyColumn(Modifier.fillMaxHeight(SHEET_HEIGHT)) {
            if (query.isBlank() && favorites.isNotEmpty()) {
                item(key = "favorites") {
                    ReorderableColumn(favorites, { "$it" }, home::setFavorites) { repo, handle ->
                        RepoNameRow(
                            repo = repo,
                            details = details[repo.key]?.summary,
                            leading = handle,
                            trailing = { IconButton(Octicons.X16, "Remove $repo", { home.toggleFavorite(repo) }, iconSize = 16.dp) },
                        )
                    }
                }
                item(key = "own") { SectionHeader("Your repositories") }
            }
            val addable = if (query.isBlank()) found.copy(repos = found.repos.filter { it.repo.key !in favoriteKeys }) else found
            foundRepos(addable, finder::retry) { repo ->
                val isFavorite = repo.repo.key in favoriteKeys
                RepoNameRow(repo.repo, repo, onClick = { home.toggleFavorite(repo.repo) }) {
                    Octicon(
                        if (isFavorite) Octicons.CheckCircleFill16 else Octicons.PlusCircle16,
                        if (isFavorite) "Is a favorite" else "Add to favorites",
                        tint = if (isFavorite) PrimerTheme.colors.foreground.success else PrimerTheme.colors.foreground.muted,
                    )
                }
            }
        }
    }
}

private const val SHEET_HEIGHT = 0.75f

private fun LazyListScope.foundRepos(found: FoundRepos, onRetry: () -> Unit, row: @Composable (RepoSummary) -> Unit) {
    items(found.repos, key = { it.repo.key }) { row(it) }
    when {
        found.error != null -> item(key = "error") { ErrorState(found.error, onRetry) }
        found.loading && found.repos.isEmpty() -> item(key = "loading") { SkeletonList(rows = 5) }
        found.repos.isEmpty() -> item(key = "empty") { Blankslate("No repositories found", icon = Octicons.Repo24) }
    }
}

/** One line with avatar, owner and name, and the description below. */
@Composable
fun RepoNameRow(
    repo: RepoId,
    details: RepoSummary?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ActionListItem(
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
        leading = {
            leading?.invoke()
            Avatar(details?.ownerAvatarUrl, null, size = 32.dp, square = true)
        },
        trailing = trailing,
    ) {
        Column {
            Text("$repo", style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (!details?.description.isNullOrBlank()) {
                Text(
                    details.description.orEmpty(),
                    style = PrimerTheme.typography.caption,
                    color = PrimerTheme.colors.foreground.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
