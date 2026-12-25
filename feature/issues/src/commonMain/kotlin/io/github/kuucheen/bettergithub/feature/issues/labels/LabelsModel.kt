package io.github.kuucheen.bettergithub.feature.issues.labels

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.LabelOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.LabelOrderField
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.CreateRepoLabelMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.DeleteRepoLabelMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.LabelCountsQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.RepoLabelsQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.UpdateRepoLabelMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.LabelRow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class RepoLabel(val id: String, val name: String, val color: String, val description: String)

/** What the user enters for a new or existing label. */
data class LabelInput(val name: String, val color: String, val description: String)

enum class LabelSort(val title: String, val field: LabelOrderField, val direction: OrderDirection) {
    NameAscending("Alphabetically", LabelOrderField.NAME, OrderDirection.ASC),
    NameDescending("Reverse alphabetically", LabelOrderField.NAME, OrderDirection.DESC),
    MostIssues("Most issues", LabelOrderField.ISSUE_COUNT, OrderDirection.DESC),
    FewestIssues("Fewest issues", LabelOrderField.ISSUE_COUNT, OrderDirection.ASC),
}

class LabelsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _sort = MutableStateFlow(LabelSort.NameAscending)
    val sort: StateFlow<LabelSort> = _sort.asStateFlow()

    private val _openCounts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** The number of open issues by the id of the label. Arrives after the labels themselves. */
    val openCounts: StateFlow<Map<String, Int>> = _openCounts.asStateFlow()

    private var searchJob: Job? = null

    val labels: Pager<RepoLabel> = pager(RepoLabel::id) { cursor ->
        val order = LabelOrder(field = _sort.value.field, direction = _sort.value.direction)
        val query = RepoLabelsQuery(repo.owner, repo.name, _search.value.trim().ifEmpty { null }, order, cursor)
        val page = github.query(query).repository?.labels ?: throw GitHubException.NotFound()
        val labels = page.nodes.orEmpty().mapNotNull { it?.labelRow?.toLabel() }
        countIssues(labels)
        Page(labels, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount)
    }

    private fun countIssues(labels: List<RepoLabel>) {
        viewModelScope.launch {
            try {
                val counted = github.query(LabelCountsQuery(labels.map { it.id })).nodes.mapNotNull { it?.onLabel }
                _openCounts.update { counts -> counts + counted.associate { it.id to it.issues.totalCount } }
            } catch (_: GitHubException) {
                // The list is just as useful without the counts.
            }
        }
    }

    fun search(text: String) {
        _search.value = text
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DELAY)
            labels.refresh(clear = true)
        }
    }

    fun sortBy(sort: LabelSort) {
        _sort.value = sort
        labels.refresh(clear = true)
    }

    fun create(repositoryId: String, input: LabelInput, onDone: () -> Unit) {
        action(SAVE) {
            val mutation = CreateRepoLabelMutation(repositoryId, input.name, input.color, input.description)
            val label = github.mutate(mutation).createLabel?.label?.labelRow?.toLabel() ?: return@action
            labels.update { listOf(label) + it }
            onDone()
        }
    }

    fun edit(label: RepoLabel, input: LabelInput, onDone: () -> Unit) {
        action(SAVE) {
            val mutation = UpdateRepoLabelMutation(label.id, input.name, input.color, input.description)
            val changed = github.mutate(mutation).updateLabel?.label?.labelRow?.toLabel() ?: return@action
            labels.update { all -> all.map { if (it.id == changed.id) changed else it } }
            onDone()
        }
    }

    fun delete(label: RepoLabel) {
        val before = labels.state.value.items
        labels.update { it - label }
        action("delete-${label.id}", onError = { labels.update { before } }) {
            github.mutate(DeleteRepoLabelMutation(label.id))
            showMessage("Deleted \"${label.name}\"")
        }
    }

    companion object {
        const val SAVE = "save"
        private const val SEARCH_DELAY = 300L
    }
}

private fun LabelRow.toLabel() = RepoLabel(id, name, color, description.orEmpty())
