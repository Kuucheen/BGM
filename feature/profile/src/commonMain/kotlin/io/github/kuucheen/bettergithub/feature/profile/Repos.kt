package io.github.kuucheen.bettergithub.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.feature.profile.graphql.AddStarMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.RemoveStarMutation
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.RepoFields

/** A repository in a list, with what is needed to star it. */
@Immutable
data class RepoItem(val id: String, val summary: RepoSummary, val isStarred: Boolean) {
    /** The item after the user starred it or took the star back. */
    fun withStar(starred: Boolean): RepoItem {
        if (starred == isStarred) return this
        return copy(summary = summary.copy(stars = summary.stars + if (starred) 1 else -1), isStarred = starred)
    }
}

internal fun RepoFields.toItem() = RepoItem(
    id = id,
    summary = RepoSummary(
        repo = RepoId(owner.login, name),
        description = description,
        isPrivate = isPrivate,
        isFork = isFork,
        isArchived = isArchived,
        language = primaryLanguage?.name,
        languageColor = primaryLanguage?.color,
        stars = stargazerCount,
        forks = forkCount,
        updatedAt = pushedAt,
        ownerAvatarUrl = owner.avatarUrl,
        forkedFrom = parent?.let { RepoId.parse(it.nameWithOwner) },
    ),
    isStarred = viewerHasStarred,
)

internal suspend fun GitHubClient.setStarred(repoId: String, starred: Boolean) {
    mutate(if (starred) AddStarMutation(repoId) else RemoveStarMutation(repoId))
}

@Composable
internal fun StarButton(isStarred: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null) {
    IconButton(
        icon = if (isStarred) Octicons.StarFill16 else Octicons.Star16,
        contentDescription = if (isStarred) "Unstar" else "Star",
        onClick = onClick,
        modifier = modifier,
        tint = if (isStarred) PrimerTheme.colors.button.star else PrimerTheme.colors.foreground.muted,
        iconSize = 16.dp,
        onLongClick = onLongClick,
    )
}
