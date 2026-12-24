package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.BranchSearchQuery
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Finds branches on the server, because a repository can have thousands. */
class BranchSearchModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val query = MutableStateFlow("")

    /** Null while the first ones are loading. */
    val branches: StateFlow<List<String>?> = query
        .mapLatest {
            if (it.isNotEmpty()) delay(300)
            find(it)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    fun search(text: String) {
        query.value = text.trim()
    }

    private suspend fun find(text: String): List<String> = try {
        github.query(BranchSearchQuery(repo.owner, repo.name, text.ifEmpty { null })).repository?.refs?.nodes.orEmpty().mapNotNull { it?.name }
    } catch (e: GitHubException) {
        showMessage(e.message)
        emptyList()
    }
}

@Composable
internal fun BranchPicker(
    repo: RepoId,
    title: String,
    selected: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    model: BranchSearchModel = koinViewModel { parametersOf(repo) },
) {
    val branches by model.branches.collectAsStateWithLifecycle()
    SelectPanel(
        title = title,
        items = branches.orEmpty(),
        selected = setOfNotNull(selected),
        onApply = { onPick(it.first()) },
        onDismiss = {
            model.search("")
            onDismiss()
        },
        searchText = { it },
        multiSelect = false,
        loading = branches == null,
        placeholder = "Find a branch",
        emptyText = "No branches found",
        onSearch = model::search,
    ) { Text(it) }
}
