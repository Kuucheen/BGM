package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.graphql.RecentRepositoriesQuery
import io.github.kuucheen.bettergithub.feature.copilot.graphql.RepositorySearchQuery
import io.github.kuucheen.bettergithub.feature.copilot.graphql.fragment.RepositoryChoiceFields
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import org.koin.compose.viewmodel.koinViewModel

/** A repository with everything the APIs of this module want to know about it. */
@Immutable
internal data class RepositoryChoice(
    val repo: RepoId,
    val databaseId: Long,
    val isPrivate: Boolean,
    val ownerAvatarUrl: String,
    val defaultBranch: String?,
)

internal fun RepositoryChoiceFields.toChoice(): RepositoryChoice? = databaseId?.let {
    RepositoryChoice(RepoId(owner.login, name), it.toLong(), isPrivate, owner.avatarUrl, defaultBranchRef?.name)
}

/** A list of suggestions that changes while the user types. Null while it is loading. */
internal abstract class SuggestionModel<T> : ScreenModel() {
    private val query = MutableStateFlow("")

    val suggestions: StateFlow<List<T>?> = query
        .debounce { if (it.isEmpty()) 0.milliseconds else 300.milliseconds }
        .transformLatest { text ->
            emit(null)
            emit(loadOrExplain(text.trim()))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun search(text: String) {
        query.value = text
    }

    protected abstract suspend fun load(query: String): List<T>

    private suspend fun loadOrExplain(query: String): List<T> = try {
        load(query)
    } catch (e: GitHubException) {
        showMessage(e.message)
        emptyList()
    }
}

/** Offers the user's own repositories first and searches all of GitHub once something is typed. */
internal class RepositoryPickerModel(private val github: GitHubClient) : SuggestionModel<RepositoryChoice>() {
    override suspend fun load(query: String): List<RepositoryChoice> = if (query.isEmpty()) {
        github.query(RecentRepositoriesQuery()).viewer.repositories.nodes.orEmpty().mapNotNull { it?.repositoryChoiceFields?.toChoice() }
    } else {
        github.query(RepositorySearchQuery(repositorySearch(query))).search.nodes.orEmpty()
            .mapNotNull { it?.onRepository?.repositoryChoiceFields?.toChoice() }
    }
}

/** `owner/na` looks for names that start with `na` among the repositories of `owner`. */
internal fun repositorySearch(text: String): String {
    val owner = text.substringBefore('/', "").trim()
    val name = text.substringAfter('/').trim()
    return listOfNotNull(name.ifEmpty { null }, "in:name", "fork:true", owner.ifEmpty { null }?.let { "user:$it" }).joinToString(" ")
}

@Composable
internal fun RepositoryPicker(
    selected: RepositoryChoice?,
    onSelect: (RepositoryChoice) -> Unit,
    onDismiss: () -> Unit,
    model: RepositoryPickerModel = koinViewModel(),
) {
    val suggestions by model.suggestions.collectAsStateWithLifecycle()
    ShowMessages(model)
    SelectPanel(
        title = "Select a repository",
        items = suggestions.orEmpty(),
        selected = setOfNotNull(selected),
        onApply = { chosen -> chosen.firstOrNull()?.let(onSelect) },
        onDismiss = {
            model.search("")
            onDismiss()
        },
        searchText = { "${it.repo}" },
        multiSelect = false,
        loading = suggestions == null,
        placeholder = "Search repositories",
        emptyText = "No repositories found",
        onSearch = model::search,
    ) { choice ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(choice.ownerAvatarUrl, null)
            Text("${choice.repo}", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
            if (choice.isPrivate) Octicon(Octicons.Lock16, "Private", tint = PrimerTheme.colors.foreground.muted)
        }
    }
}
