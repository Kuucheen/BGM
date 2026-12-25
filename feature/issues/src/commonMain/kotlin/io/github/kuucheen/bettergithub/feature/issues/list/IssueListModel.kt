package io.github.kuucheen.bettergithub.feature.issues.list

import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.MetadataActions
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.SubjectRef
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueClosedStateReason
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.issues.graphql.CloseIssueMutation
import io.github.kuucheen.bettergithub.feature.issues.graphql.CountIssuesQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.PinnedIssuesQuery
import io.github.kuucheen.bettergithub.feature.issues.graphql.ReopenIssueMutation
import kotlin.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a list of issues starts with. Without [repo] it covers all repositories. */
data class IssueListStart(val repo: RepoId?, val query: IssueQuery)

data class IssueCounts(val open: Int, val closed: Int)

/** The issues pinned in a repository, and whether the viewer may open new ones. */
@Immutable
data class RepoIssues(val pinned: List<IssueItem>, val canCreate: Boolean)

/** The list of issues of one repository, or of all of them. */
class IssueListModel(private val start: IssueListStart, private val github: GitHubClient) : ScreenModel() {
    private val metadata = MetadataActions(github)

    private val _text = MutableStateFlow(start.query.toString())

    /** What is in the search field. The list follows as soon as the user pauses typing. */
    val text: StateFlow<String> = _text.asStateFlow()

    private val _query = MutableStateFlow(start.query)
    val query: StateFlow<IssueQuery> = _query.asStateFlow()

    private val _counts = MutableStateFlow<IssueCounts?>(null)
    val counts: StateFlow<IssueCounts?> = _counts.asStateFlow()

    private val _selection = MutableStateFlow<Set<String>>(emptySet())

    /** Ids of the issues chosen for changing several at once. */
    val selection: StateFlow<Set<String>> = _selection.asStateFlow()

    private var typing: Job? = null
    private var counting: Job? = null

    val issues: Pager<IssueItem> = pager(IssueItem::id) { cursor ->
        val query = _query.value
        if (cursor == null) count(query)
        github.searchIssues(query.toSearch(start.repo), cursor)
    }

    val overview: Loader<RepoIssues> = loader {
        val repo = checkNotNull(start.repo) { "Only repositories have pinned issues" }
        github.cachedQuery(PinnedIssuesQuery(repo.owner, repo.name)).map { cached ->
            val data = cached.value.repository ?: throw GitHubException.NotFound()
            val pinned = data.pinnedIssues?.nodes.orEmpty().mapNotNull { it?.issue?.listIssue?.toItem() }
            Cached(RepoIssues(pinned, data.viewerCanCreateIssues), cached.isFresh)
        }
    }

    fun type(text: String) {
        _text.value = text
        typing?.cancel()
        typing = viewModelScope.launch {
            delay(TYPING_PAUSE)
            show(IssueQuery.parse(text))
        }
    }

    fun filter(query: IssueQuery) {
        typing?.cancel()
        _text.value = query.toString()
        show(query)
    }

    private fun show(query: IssueQuery) {
        if (query == _query.value) return
        _query.value = query
        _selection.value = emptySet()
        issues.refresh(clear = true)
    }

    private fun count(query: IssueQuery) {
        counting?.cancel()
        counting = viewModelScope.launch {
            _counts.value = try {
                val search = { open: Boolean -> query.withState(open).toSearch(start.repo) }
                val data = github.query(CountIssuesQuery(search(true), search(false)))
                IssueCounts(data.open.issueCount, data.closed.issueCount)
            } catch (_: GitHubException) {
                null // The list itself shows what went wrong.
            }
        }
    }

    fun toggleSelected(issue: IssueItem) = _selection.update { if (issue.id in it) it - issue.id else it + issue.id }

    fun clearSelection() {
        _selection.value = emptySet()
    }

    fun close(issues: List<IssueItem>, reason: IssueClosedStateReason) {
        val state = if (reason == IssueClosedStateReason.COMPLETED) SubjectState.IssueClosed else SubjectState.IssueNotPlanned
        val now = Clock.System.now()
        change(issues.filter { it.isOpen }, { it.copy(subject = it.subject.copy(state = state), closedAt = now) }) {
            github.mutate(CloseIssueMutation(it.id, reason, duplicateOf = null))
        }
    }

    fun reopen(issues: List<IssueItem>) {
        change(issues.filter { !it.isOpen }, { it.copy(subject = it.subject.copy(state = SubjectState.IssueOpen), closedAt = null) }) {
            github.mutate(ReopenIssueMutation(it.id))
        }
    }

    /** Adds and removes what changed between [from] and [to], and leaves other labels of the [issues] alone. */
    fun changeLabels(issues: List<IssueItem>, from: List<LabelUi>, to: List<LabelUi>) {
        change(issues, { it.copy(labels = it.labels.changed(from, to, LabelUi::id)) }) { metadata.changeLabels(it.id, from, to) }
    }

    /** Like [changeLabels] for the people assigned to the [issues]. */
    fun changeAssignees(issues: List<IssueItem>, from: List<ActorUi>, to: List<ActorUi>) {
        change(issues, { it.copy(assignees = it.assignees.changed(from, to, ActorUi::id)) }) { metadata.changeAssignees(it.id, from, to) }
    }

    fun setMilestone(issues: List<IssueItem>, milestone: MilestoneUi?) {
        change(issues, { it.copy(milestone = milestone) }) {
            metadata.setMilestone(SubjectRef(it.id, it.subject.repo, it.subject.number, SubjectKind.Issue), milestone)
        }
    }

    /**
     * Shows the change at once and then saves it for one issue after another. Issues stay in the list even if they no longer
     * match, so that the user sees what happened. When saving fails, the ones that weren't saved go back to how they were.
     */
    private fun change(items: List<IssueItem>, apply: (IssueItem) -> IssueItem, save: suspend (IssueItem) -> Unit) {
        val unsaved = items.associateBy { it.id }.toMutableMap()
        issues.update { list -> list.map { if (it.id in unsaved) apply(it) else it } }
        _selection.value = emptySet()
        action(
            key = "change-${unsaved.keys}",
            onError = { issues.update { list -> list.map { unsaved[it.id] ?: it } } },
        ) {
            items.forEach {
                save(it)
                unsaved -= it.id
            }
            if (items.size > 1) showMessage("Updated ${items.size} issues")
        }
    }

    private companion object {
        const val TYPING_PAUSE = 600L
    }
}

/** Applies the difference between [from] and [to] to a list that may also have other entries. */
internal fun <T> List<T>.changed(from: List<T>, to: List<T>, key: (T) -> Any): List<T> {
    val before = from.map(key).toSet()
    val after = to.map(key).toSet()
    val kept = filter { key(it) !in before - after }
    val present = kept.map(key).toSet()
    return kept + to.filter { key(it) !in before && key(it) !in present }
}

/** What all of the [issues] have in common, which is what a picker for several issues shows as selected. */
internal fun <T> List<IssueItem>.inCommon(key: (T) -> Any, values: (IssueItem) -> List<T>): List<T> =
    firstOrNull()?.let(values).orEmpty().filter { value -> all { issue -> values(issue).any { key(it) == key(value) } } }
