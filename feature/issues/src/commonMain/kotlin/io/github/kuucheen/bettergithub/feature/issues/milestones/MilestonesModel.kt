package io.github.kuucheen.bettergithub.feature.issues.milestones

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.MilestoneOrder
import io.github.kuucheen.bettergithub.core.network.graphql.type.MilestoneOrderField
import io.github.kuucheen.bettergithub.core.network.graphql.type.MilestoneState
import io.github.kuucheen.bettergithub.core.network.graphql.type.OrderDirection
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.RepoMilestonesQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class MilestoneSort(val title: String, val field: MilestoneOrderField, val direction: OrderDirection) {
    Updated("Recently updated", MilestoneOrderField.UPDATED_AT, OrderDirection.DESC),
    ClosestDueDate("Closest due date", MilestoneOrderField.DUE_DATE, OrderDirection.ASC),
    FurthestDueDate("Furthest due date", MilestoneOrderField.DUE_DATE, OrderDirection.DESC),
    Newest("Newest", MilestoneOrderField.CREATED_AT, OrderDirection.DESC),
    Oldest("Oldest", MilestoneOrderField.CREATED_AT, OrderDirection.ASC),
}

data class MilestonesFilter(val closed: Boolean = false, val sort: MilestoneSort = MilestoneSort.Updated)

data class MilestoneCounts(val open: Int, val closed: Int)

class MilestonesModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    private val api = MilestoneApi(repo, github)

    private val _filter = MutableStateFlow(MilestonesFilter())
    val filter: StateFlow<MilestonesFilter> = _filter.asStateFlow()

    private val _counts = MutableStateFlow<MilestoneCounts?>(null)
    val counts: StateFlow<MilestoneCounts?> = _counts.asStateFlow()

    val milestones: Pager<Milestone> = pager(Milestone::number) { cursor ->
        val (closed, sort) = _filter.value
        val order = MilestoneOrder(field = sort.field, direction = sort.direction)
        val state = if (closed) MilestoneState.CLOSED else MilestoneState.OPEN
        val data = github.query(RepoMilestonesQuery(repo.owner, repo.name, state, order, cursor)).repository
            ?: throw GitHubException.NotFound()
        _counts.value = MilestoneCounts(data.open?.totalCount ?: 0, data.closed?.totalCount ?: 0)
        val page = data.milestones ?: throw GitHubException.NotFound()
        Page(
            page.nodes.orEmpty().mapNotNull { it?.milestoneDetails?.toMilestone() },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.totalCount,
        )
    }

    fun filter(filter: MilestonesFilter) {
        if (filter == _filter.value) return
        _filter.value = filter
        milestones.refresh(clear = true)
    }

    fun create(input: MilestoneInput, onDone: () -> Unit) {
        action(SAVE) {
            api.create(input)
            onDone()
            milestones.refresh()
        }
    }

    fun edit(milestone: Milestone, input: MilestoneInput, onDone: () -> Unit) {
        action(SAVE) {
            api.edit(milestone.number, input)
            onDone()
            milestones.refresh()
        }
    }

    fun setClosed(milestone: Milestone, closed: Boolean) {
        val change = if (closed) 1 else -1
        removeFromList(milestone, { MilestoneCounts(it.open - change, it.closed + change) }) {
            api.setClosed(milestone.number, closed)
            showMessage(if (closed) "Closed \"${milestone.title}\"" else "Reopened \"${milestone.title}\"")
        }
    }

    fun delete(milestone: Milestone) {
        removeFromList(milestone, { if (milestone.isClosed) it.copy(closed = it.closed - 1) else it.copy(open = it.open - 1) }) {
            api.delete(milestone.number)
            showMessage("Deleted \"${milestone.title}\"")
        }
    }

    private fun removeFromList(milestone: Milestone, updateCounts: (MilestoneCounts) -> MilestoneCounts, change: suspend () -> Unit) {
        val listBefore = milestones.state.value.items
        val countsBefore = _counts.value
        milestones.update { it - milestone }
        _counts.update { it?.let(updateCounts) }
        action(
            key = "milestone-${milestone.number}",
            onError = {
                milestones.update { listBefore }
                _counts.value = countsBefore
            },
            block = change,
        )
    }

    companion object {
        const val SAVE = "save"
    }
}
