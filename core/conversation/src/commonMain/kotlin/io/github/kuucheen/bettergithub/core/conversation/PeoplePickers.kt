package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.graphql.OrganizationTeamsQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.SuggestedAssigneesQuery
import io.github.kuucheen.bettergithub.core.conversation.graphql.SuggestedReviewersQuery
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Chooses the people and agents, such as Copilot, who work on something. With [subjectId], the node id of an existing issue or
 * pull request, its participants are suggested first.
 */
@Composable
fun AssigneePicker(
    repo: RepoId,
    selected: List<ActorUi>,
    onApply: (List<ActorUi>) -> Unit,
    onDismiss: () -> Unit,
    subjectId: String? = null,
) {
    val search = rememberRemoteSearch(repo, subjectId) { query ->
        if (subjectId == null) {
            query(RepoAssigneesQuery(repo.owner, repo.name, query)).repository?.suggestedActors?.nodes.orEmpty()
                .mapNotNull { it?.actorFields?.toUi() }
        } else {
            val subject = query(SuggestedAssigneesQuery(subjectId, query)).node
            subject?.onIssue?.suggestedActors?.nodes?.mapNotNull { it?.actorFields?.toUi() }
                ?: subject?.onPullRequest?.suggestedActors?.nodes.orEmpty().mapNotNull { it?.actorFields?.toUi() }
        }
    }
    SearchPanel(
        title = "Assign people",
        search = search,
        selected = selected,
        key = ActorUi::id,
        onApply = onApply,
        onDismiss = onDismiss,
        placeholder = "Filter assignees",
        emptyText = "Nobody matches",
    ) { ActorRow(it) }
}

/** Chooses the people and teams who should review the pull request with the node id [pullId]. */
@Composable
fun ReviewerPicker(repo: RepoId, pullId: String, selected: List<ActorUi>, onApply: (List<ActorUi>) -> Unit, onDismiss: () -> Unit) {
    val search = rememberRemoteSearch(repo, pullId) { query -> reviewers(repo, pullId, query) }
    SearchPanel(
        title = "Request up to 15 reviewers",
        search = search,
        selected = selected,
        key = ActorUi::id,
        onApply = onApply,
        onDismiss = onDismiss,
        placeholder = "Filter reviewers",
        emptyText = "Nobody matches",
    ) { ActorRow(it) }
}

private suspend fun GitHubClient.reviewers(repo: RepoId, pullId: String, query: String?): List<ActorUi> = coroutineScope {
    val people = async {
        query(SuggestedReviewersQuery(pullId, query)).node?.onPullRequest?.suggestedReviewerActors?.nodes.orEmpty()
            .mapNotNull { suggestion -> suggestion?.takeIf { !it.isAuthor }?.reviewer?.actorFields?.toUi() }
    }
    // The organization is null for repositories of people.
    val teams = async {
        query(OrganizationTeamsQuery(repo.owner, query)).organization?.teams?.nodes.orEmpty().filterNotNull()
            .map { ActorUi(it.id, it.combinedSlug, it.name, it.smallAvatarUrl, it.url, ActorKind.Team) }
    }
    people.await() + teams.await()
}

@Composable
internal fun ActorRow(actor: ActorUi) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Avatar(actor.avatarUrl, null, size = 28.dp, square = actor.hasSquareAvatar)
        Column {
            Text(actor.displayName, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            actor.name?.takeIf { it != actor.displayName }?.let {
                MutedCaption(it)
            }
        }
    }
}
