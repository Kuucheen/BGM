package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.RefOrderField
import io.github.kuucheen.bettergithub.core.ui.LoadMoreEffect
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.pagedItems
import io.github.kuucheen.bettergithub.feature.repo.graphql.SearchRefsQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

data class RefFilter(val tags: Boolean = false, val query: String = "")

class RefPickerModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(RefFilter())
    val filter: StateFlow<RefFilter> = _filter.asStateFlow()

    /** New tags come first. GitHub can't sort branches by date, so they are listed by name. */
    val refs: Pager<RepoRef> = pager(RepoRef::qualifiedName) { cursor ->
        val (tags, query) = filter.value
        val prefix = if (tags) "refs/tags/" else "refs/heads/"
        val order = if (tags) RefOrder(
            OrderDirection.DESC, RefOrderField.TAG_COMMIT_DATE,
        ) else RefOrder(OrderDirection.ASC, RefOrderField.ALPHABETICAL)
        val page = github.query(
            SearchRefsQuery(repo.owner, repo.name, prefix, query.trim().ifEmpty { null }, order, cursor),
        ).repository?.refs
            ?: throw GitHubException.NotFound()
        Page(
            page.nodes.orEmpty().mapNotNull { it?.let { ref -> RepoRef(ref.name, tags) } },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
        )
    }

    init {
        viewModelScope.launch { filter.drop(1).debounce(250).collect { refs.refresh(clear = true) } }
    }

    fun search(query: String) = _filter.update { it.copy(query = query) }

    fun showTags(tags: Boolean) = _filter.update { it.copy(tags = tags) }
}

/** Switches between branches and tags, like the branch menu above the files on github.com. */
@Composable
internal fun RefPicker(
    repo: RepoId,
    current: RepoRef?,
    defaultBranch: String?,
    onPick: (RepoRef) -> Unit,
    onDismiss: () -> Unit,
    model: RefPickerModel = koinViewModel(key = "refs:$repo") { parametersOf(repo) },
) {
    val filter by model.filter.collectAsStateWithLifecycle()
    val state by model.refs.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    ShowMessages(model)
    LoadMoreEffect(listState, model.refs)
    BottomSheet(onDismiss, title = "Switch branches/tags", scrollable = false) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            SegmentedControl(listOf("Branches", "Tags"), if (filter.tags) 1 else 0, { model.showTags(it == 1) })
            SearchInput(filter.query, model::search, placeholder = if (filter.tags) "Find a tag" else "Find a branch…")
        }
        Divider()
        LazyColumn(Modifier.fillMaxWidth().height(420.dp), listState) {
            if (!filter.tags && filter.query.isBlank() && defaultBranch != null) {
                item(key = "default") { RefRow(RepoRef(defaultBranch), current, isDefault = true, onPick) }
            }
            pagedItems(
                state = state.copy(items = state.items.filter { it.isTag || it.name != defaultBranch || filter.query.isNotBlank() }),
                onRetry = model.refs::retry,
                key = RepoRef::qualifiedName,
                dividers = false,
                empty = {
                    Text(
                        if (filter.tags) "No tags found" else "No other branches found",
                        Modifier.padding(16.dp),
                        color = PrimerTheme.colors.foreground.muted,
                    )
                },
            ) { RefRow(it, current, isDefault = !it.isTag && it.name == defaultBranch, onPick) }
        }
    }
}

@Composable
private fun RefRow(ref: RepoRef, current: RepoRef?, isDefault: Boolean, onPick: (RepoRef) -> Unit) {
    val selected = ref == current
    ActionListItem(
        onClick = { onPick(ref) },
        selected = selected,
        leading = {
            val icon = if (selected) Octicons.Check16 else if (ref.isTag) Octicons.Tag16 else Octicons.GitBranch16
            Octicon(icon, if (selected) "Selected" else null, tint = PrimerTheme.colors.foreground.muted)
        },
        trailing = if (isDefault) ({ Label("default", variant = LabelVariant.Muted) }) else null,
    ) { Text(ref.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) }
}
