package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.copilot.graphql.BranchSearchQuery
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal data class Branch(val name: String, val isDefault: Boolean)

internal class BranchPickerModel(private val repo: RepoId, private val github: GitHubClient) : SuggestionModel<Branch>() {
    override suspend fun load(query: String): List<Branch> {
        val repository = github.query(BranchSearchQuery(repo.owner, repo.name, query)).repository ?: throw GitHubException.NotFound()
        val default = repository.defaultBranchRef?.name
        val names = repository.refs?.nodes.orEmpty().mapNotNull { it?.name }
        // The default branch may be too far down the alphabet to be among the first results.
        val all = if (query.isEmpty() && default != null) listOf(default) + (names - default) else names
        return all.map { Branch(it, it == default) }
    }
}

@Composable
internal fun BranchPicker(
    repo: RepoId,
    selected: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    model: BranchPickerModel = koinViewModel(key = "branches:$repo") { parametersOf(repo) },
) {
    val suggestions by model.suggestions.collectAsStateWithLifecycle()
    ShowMessages(model)
    SelectPanel(
        title = "Select a branch",
        items = suggestions.orEmpty(),
        selected = suggestions.orEmpty().filter { it.name == selected }.toSet(),
        onApply = { chosen -> chosen.firstOrNull()?.let { onSelect(it.name) } },
        onDismiss = {
            model.search("")
            onDismiss()
        },
        searchText = Branch::name,
        multiSelect = false,
        loading = suggestions == null,
        placeholder = "Find a branch",
        emptyText = "No branches found",
        onSearch = model::search,
    ) { branch ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                branch.name,
                Modifier.weight(1f),
                style = PrimerTheme.typography.codeInline,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (branch.isDefault) Label("default", variant = LabelVariant.Muted)
        }
    }
}
