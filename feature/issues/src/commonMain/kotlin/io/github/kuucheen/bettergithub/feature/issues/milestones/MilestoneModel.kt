package io.github.kuucheen.bettergithub.feature.issues.milestones

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.RepoMilestoneQuery
import io.github.kuucheen.bettergithub.feature.issues.list.IssueFilter
import io.github.kuucheen.bettergithub.feature.issues.list.IssueItem
import io.github.kuucheen.bettergithub.feature.issues.list.IssueQuery
import io.github.kuucheen.bettergithub.feature.issues.list.searchIssues
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/** Identifies a milestone. */
data class MilestoneStart(val repo: RepoId, val number: Int)

/** A milestone with the issues and pull requests that belong to it. */
class MilestoneModel(private val start: MilestoneStart, private val github: GitHubClient) : ScreenModel() {
    private val repo = start.repo
    private val api = MilestoneApi(repo, github)

    private val _showsOpen = MutableStateFlow(true)

    /** Whether the list shows open or closed issues. */
    val showsOpen: StateFlow<Boolean> = _showsOpen.asStateFlow()

    val milestone: Loader<Milestone> = loader {
        github.cachedQuery(RepoMilestoneQuery(repo.owner, repo.name, start.number)).map { cached ->
            val milestone = cached.value.repository?.milestone ?: throw GitHubException.NotFound()
            Cached(milestone.milestoneDetails.toMilestone(), cached.isFresh)
        }
    }

    /** Only shown once the milestone is loaded, because the search needs its title. */
    val issues: Pager<IssueItem> = pager(IssueItem::id) { cursor ->
        val title = milestone.state.value.valueOrNull?.title ?: throw GitHubException.NotFound()
        val query = IssueQuery.parse("repo:$repo").with(IssueFilter.Milestone, listOf(title)).withState(_showsOpen.value)
        val page = github.searchIssues("$query sort:updated-desc", cursor)
        // All of them belong to this milestone, so the rows don't have to repeat it.
        page.copy(items = page.items.map { it.copy(milestone = null) })
    }

    fun show(open: Boolean) {
        if (open == _showsOpen.value) return
        _showsOpen.value = open
        issues.refresh(clear = true)
    }

    fun edit(input: MilestoneInput, onDone: () -> Unit) {
        action(SAVE) {
            api.edit(start.number, input)
            onDone()
            milestone.reload()
        }
    }

    fun setClosed(closed: Boolean) {
        milestone.update { it.copy(isClosed = closed, closedAt = if (closed) Clock.System.now() else null) }
        action("state", onError = { milestone.update { it.copy(isClosed = !closed, closedAt = null) } }) {
            api.setClosed(start.number, closed)
        }
    }

    fun delete(onDone: () -> Unit) {
        action("delete") {
            api.delete(start.number)
            onDone()
        }
    }

    companion object {
        const val SAVE = "save"
    }
}
