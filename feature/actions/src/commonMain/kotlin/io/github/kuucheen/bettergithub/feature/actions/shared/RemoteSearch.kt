package io.github.kuucheen.bettergithub.feature.actions.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import io.github.kuucheen.bettergithub.feature.actions.graphql.BranchNamesQuery
import io.github.kuucheen.bettergithub.feature.actions.graphql.PeopleQuery
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** Searches on GitHub while the user types. The empty text finds a first selection. */
class RemoteSearch<T>(private val scope: CoroutineScope, private val find: suspend (query: String?) -> List<T>) {
    private val query = MutableStateFlow<String?>(null)
    private val _results = MutableStateFlow<List<T>?>(null)

    /** Null while searching. */
    val results: StateFlow<List<T>?> = _results.asStateFlow()

    fun search(text: String) {
        if (query.value == null) scope.launch { query.collectLatest { if (it != null) load(it) } }
        query.value = text.trim()
    }

    private suspend fun load(text: String) {
        _results.value = null
        if (text.isNotEmpty()) delay(250.milliseconds)
        _results.value = try {
            find(text.ifEmpty { null })
        } catch (_: GitHubException) {
            emptyList()
        }
    }
}

fun branchSearch(scope: CoroutineScope, repo: RepoId, github: GitHubClient) = RemoteSearch(scope) { query ->
    github.query(BranchNamesQuery(repo.owner, repo.name, query)).repository?.refs?.nodes.orEmpty().mapNotNull { it?.name }
}

fun peopleSearch(scope: CoroutineScope, repo: RepoId, github: GitHubClient) = RemoteSearch(scope) { query ->
    github.query(PeopleQuery(repo.owner, repo.name, query)).repository?.mentionableUsers?.nodes.orEmpty()
        .mapNotNull { user -> user?.let { UserSummary(it.login, it.name, it.avatarUrl) } }
}

/** Lets the user pick a branch. [first] is listed on top, for example the default branch. */
@Composable
fun BranchPanel(
    search: RemoteSearch<String>,
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    first: String? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val names by search.results.collectAsStateWithLifecycle()
    LaunchedEffect(search) { search.search("") }
    SelectPanel(
        title = "Switch branches",
        items = names.orEmpty().sortedByDescending { it == first },
        selected = setOfNotNull(selected),
        onApply = { onSelect(it.first()) },
        onDismiss = onDismiss,
        searchText = { it },
        multiSelect = false,
        loading = names == null,
        placeholder = "Find a branch",
        emptyText = "No branches found",
        onSearch = search::search,
        footer = footer,
    ) { name ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (name == first) Label("default")
        }
    }
}
