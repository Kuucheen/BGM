package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.ActorKind
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.AssigneePicker
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.conversation.MilestonePicker
import io.github.kuucheen.bettergithub.core.conversation.ProjectPicker
import io.github.kuucheen.bettergithub.core.conversation.graphql.OrganizationTeamsQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.Milestone
import io.github.kuucheen.bettergithub.feature.pulls.list.selected
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.mapNotNull
import org.koin.compose.koinInject

private enum class Extra { Reviewers, Assignees, Labels, Projects, Milestone }

/** Reviewers, labels and everything else that can be set right when opening a pull request. */
@Composable
internal fun ExtrasCard(base: BaseRepo, extras: PullExtras, onChange: (PullExtras) -> Unit) {
    val repo = base.own.repo
    var open by remember { mutableStateOf<Extra?>(null) }
    BorderBox {
        ExtraRow(
            "Reviewers",
            Octicons.Eye16,
            extras.reviewers.joinToString { it.displayName }.ifEmpty { "No reviews" },
            { open = Extra.Reviewers },
        )
        Divider()
        ExtraRow(
            "Assignees",
            Octicons.Person16,
            extras.assignees.joinToString { it.displayName }.ifEmpty { "No one" },
            { open = Extra.Assignees },
        )
        Divider()
        ExtraRow("Labels", Octicons.Tag16, "None yet".takeIf { extras.labels.isEmpty() }, { open = Extra.Labels }) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                extras.labels.forEach { IssueLabel(it.name, it.color) }
            }
        }
        Divider()
        ExtraRow("Projects", Octicons.Table16, extras.projects.joinToString { it.title }.ifEmpty { "None yet" }, { open = Extra.Projects })
        Divider()
        ExtraRow("Milestone", Octicons.Milestone16, extras.milestone?.title ?: "No milestone", { open = Extra.Milestone })
    }
    val close = { open = null }
    when (open) {
        Extra.Reviewers -> NewReviewerPicker(base, extras.reviewers, { onChange(extras.copy(reviewers = it)) }, close)
        Extra.Assignees -> AssigneePicker(repo, extras.assignees, { onChange(extras.copy(assignees = it)) }, close)
        Extra.Labels -> LabelPicker(repo, extras.labels, { onChange(extras.copy(labels = it)) }, close)
        Extra.Projects -> ProjectPicker(repo, extras.projects, { onChange(extras.copy(projects = it)) }, close)
        Extra.Milestone -> MilestonePicker(repo, extras.milestone, { onChange(extras.copy(milestone = it)) }, close)
        null -> Unit
    }
}

@Composable
private fun ExtraRow(title: String, icon: ImageVector, value: String?, onClick: () -> Unit, content: @Composable () -> Unit = {}) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, null, tint = muted) },
        trailing = { Octicon(Octicons.ChevronRight16, null, tint = muted) },
    ) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        if (value != null) Text(value, style = PrimerTheme.typography.bodySmall, color = muted) else content()
    }
}

/** Like `ReviewerPicker`, whose suggestions need a pull request that exists already. */
@Composable
private fun NewReviewerPicker(base: BaseRepo, selected: List<ActorUi>, onApply: (List<ActorUi>) -> Unit, onDismiss: () -> Unit) {
    val github = koinInject<GitHubClient>()
    var search by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<ActorUi>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(search) {
        if (search.isNotEmpty()) delay(300.milliseconds)
        try {
            found = github.findReviewers(base, search.trim().ifEmpty { null })
            error = null
        } catch (e: GitHubException) {
            error = e.message
            found = emptyList()
        }
    }
    SelectPanel(
        title = "Request up to 15 reviewers",
        items = ((if (search.isEmpty()) selected else emptyList()) + found.orEmpty()).distinctBy { it.id },
        selected = selected.toSet(),
        onApply = { onApply(it.toList()) },
        onDismiss = onDismiss,
        searchText = { "${it.login} ${it.name.orEmpty()}" },
        loading = found == null,
        placeholder = "Filter reviewers",
        emptyText = error ?: "Nobody matches",
        onSearch = { search = it },
    ) { actor ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(actor.avatarUrl, null, size = 28.dp, square = actor.hasSquareAvatar)
            Text(actor.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private suspend fun GitHubClient.findReviewers(base: BaseRepo, search: String?): List<ActorUi> = coroutineScope {
    val repo = base.own.repo
    val people = async {
        query(RepoAssigneesQuery(repo.owner, repo.name, search)).repository?.suggestedActors?.nodes.orEmpty()
            .mapNotNull { it?.actorFields?.toUi() }.filter { it.login != base.viewerLogin }
    }
    // The organization is null for repositories of people.
    val teams = async {
        query(OrganizationTeamsQuery(repo.owner, search)).organization?.teams?.nodes.orEmpty().filterNotNull()
            .map { ActorUi(it.id, it.combinedSlug, it.name, it.smallAvatarUrl, it.url, ActorKind.Team) }
    }
    people.await() + teams.await()
}
