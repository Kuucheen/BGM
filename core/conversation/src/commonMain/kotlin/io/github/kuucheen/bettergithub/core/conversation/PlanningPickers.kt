package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.conversation.graphql.FindSubjectsQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoIssueTypesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoMilestonesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoProjectsQuery
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** Chooses one milestone or none. Open milestones come before closed ones. */
@Composable
fun MilestonePicker(repo: RepoId, selected: MilestoneUi?, onApply: (MilestoneUi?) -> Unit, onDismiss: () -> Unit) {
    val search = rememberRemoteSearch<MilestoneUi?>(repo) { query ->
        val milestones = query(RepoMilestonesQuery(repo.owner, repo.name, query)).repository?.milestones?.nodes.orEmpty()
            .mapNotNull { it?.milestoneFields?.toUi() }.sortedBy { it.isClosed }
        if (query == null) listOf(null) + milestones else milestones
    }
    SearchPanel(
        title = "Set milestone",
        search = search,
        selected = listOf(selected),
        key = { it?.id },
        onApply = { onApply(it.firstOrNull()) },
        onDismiss = onDismiss,
        placeholder = "Filter milestones",
        emptyText = "No milestones match",
        multiSelect = false,
    ) { milestone ->
        if (milestone == null) {
            Text("No milestone")
        } else {
            TwoLines(milestone.title, milestone.summary())
        }
    }
}

internal fun MilestoneUi.summary(): String = when {
    isClosed -> "Closed"
    dueOn != null -> "Due by ${dueOn.formatDate()}"
    else -> "No due date"
}

/** Chooses the type of an issue, such as Bug, or none. */
@Composable
fun IssueTypePicker(repo: RepoId, selected: IssueTypeUi?, onApply: (IssueTypeUi?) -> Unit, onDismiss: () -> Unit) {
    val search = rememberRemoteSearch<IssueTypeUi?>(repo) {
        val types = query(RepoIssueTypesQuery(repo.owner, repo.name)).repository?.issueTypes?.nodes.orEmpty()
        listOf(null) + types.filterNotNull().filter { it.isEnabled }.map { it.issueTypeFields.toUi() }
    }
    SelectPanel(
        title = "Select issue type",
        items = panelItems(search.items, listOf(selected), query = "", key = { it?.id }),
        selected = setOf(selected),
        onApply = { onApply(it.firstOrNull()) },
        onDismiss = onDismiss,
        searchText = { it?.name ?: "No type" },
        multiSelect = false,
        loading = search.loading,
        placeholder = "Filter types",
        emptyText = search.error ?: "No types match",
    ) { type ->
        if (type == null) {
            Text("No type")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                IssueTypeLabel(type)
                type.description?.let {
                    MutedCaption(it, maxLines = 2)
                }
            }
        }
    }
}

/** Chooses projects of the repository and its owner. */
@Composable
fun ProjectPicker(repo: RepoId, selected: List<ProjectUi>, onApply: (List<ProjectUi>) -> Unit, onDismiss: () -> Unit) {
    val search = rememberRemoteSearch(repo) { query ->
        val repository = query(RepoProjectsQuery(repo.owner, repo.name, query)).repository
        val linked = repository?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
        val owned = repository?.owner?.onProjectV2Owner?.projectsV2?.nodes.orEmpty().mapNotNull { it?.projectFields?.toUi() }
        (linked + owned).distinctBy { it.id }.filter { it.canUpdate && !it.isClosed }
    }
    SearchPanel(
        title = "Select projects",
        search = search,
        selected = selected,
        key = ProjectUi::id,
        onApply = onApply,
        onDismiss = onDismiss,
        placeholder = "Filter projects",
        emptyText = "No projects match",
    ) { project ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(Octicons.Table16, null, tint = PrimerTheme.colors.foreground.muted)
            TwoLines(project.title, "${project.owner} #${project.number}")
        }
    }
}

/**
 * Chooses pull requests that close an issue, or with [kind] `Issue` the issues a pull request closes.
 * Searches in [repo], by number too.
 */
@Composable
fun LinkedSubjectPicker(
    repo: RepoId,
    kind: SubjectKind,
    selected: List<LinkedSubject>,
    onApply: (List<LinkedSubject>) -> Unit,
    onDismiss: () -> Unit,
) {
    val noun = if (kind == SubjectKind.PullRequest) "pull requests" else "issues"
    val search = rememberRemoteSearch(repo, kind) { query ->
        val qualifier = if (kind == SubjectKind.PullRequest) "is:pr" else "is:issue"
        val text = query?.removePrefix("#") ?: "is:open"
        query(FindSubjectsQuery("repo:$repo $qualifier sort:updated-desc $text")).search.nodes.orEmpty()
            .mapNotNull { it?.subjectReference?.toUi() }
    }
    SearchPanel(
        title = "Link $noun",
        search = search,
        selected = selected,
        key = LinkedSubject::id,
        onApply = onApply,
        onDismiss = onDismiss,
        placeholder = "Search $noun",
        emptyText = "No $noun match",
    ) { subject ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            StateIcon(subject.state)
            TwoLines(subject.title, "${subject.repo}#${subject.number}")
        }
    }
}

@Composable
private fun TwoLines(title: String, description: String) {
    Column {
        Text(title, style = PrimerTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        MutedCaption(description)
    }
}
