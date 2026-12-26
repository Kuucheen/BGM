package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.TopicTag
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryLockReason
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryVisibility
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

private const val COLLAPSED_TOPICS = 8

/** Explains why a repository can't be used normally: archived, disabled or locked. */
@Composable
internal fun RepoNotices(repository: RepoOverviewQuery.Repository) {
    val modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)
    if (repository.isDisabled) {
        Banner(
            "Access to this repository has been disabled by GitHub Staff. Contact support to restore access to it.",
            modifier, BannerVariant.Critical, title = "This repository has been disabled.",
        )
    }
    if (repository.isLocked && repository.lockReason != null) {
        Banner(repository.lockReason.explanation(), modifier, BannerVariant.Warning, icon = Octicons.Lock16)
    }
    if (repository.isArchived) {
        val date = repository.archivedAt?.let { " on ${it.formatDate(alwaysShowYear = true)}" }.orEmpty()
        Banner(
            "This repository was archived by the owner$date. It is now read-only.",
            modifier,
            BannerVariant.Warning,
            icon = Octicons.Archive16,
        )
    }
}

private fun RepositoryLockReason.explanation(): String = when (this) {
    RepositoryLockReason.BILLING -> "This repository is locked due to a billing problem."
    RepositoryLockReason.MIGRATING -> "This repository is locked because it is being migrated."
    RepositoryLockReason.MOVING, RepositoryLockReason.TRANSFERRING_OWNERSHIP -> "This repository is locked while it moves to another owner."
    RepositoryLockReason.RENAME -> "This repository is locked while it is being renamed."
    RepositoryLockReason.TRADE_RESTRICTION -> "This repository is locked due to trade controls law restrictions."
    else -> "This repository is locked."
}

/** Name, origin, description, website, topics and numbers. [details] arrive a little later than the rest. */
@Composable
internal fun RepoHeading(repository: RepoOverviewQuery.Repository, details: LoadState<RepoDetailsQuery.Repository>) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(
                url = repository.owner.avatarUrl,
                contentDescription = repository.owner.login,
                size = 28.dp,
                square = repository.owner.__typename == "Organization",
                onClick = { navigator.navigate(Route.User(repository.owner.login)) },
            )
            SelectionContainer(Modifier.weight(1f, fill = false)) {
                Text(repository.name, style = PrimerTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Label(repository.kind(), variant = if (repository.isArchived) LabelVariant.Attention else LabelVariant.Muted)
        }
        RepoOrigin(repository)
        if (!repository.description.isNullOrBlank()) GitHubHtml(repository.descriptionHTML, repo = repository.id())
        repository.homepageUrl?.takeIf { it.isNotBlank() }?.let { Website(it) }
        val topics = repository.repositoryTopics.nodes.orEmpty().mapNotNull { it?.topic?.name }
        if (topics.isNotEmpty()) Topics(topics)
        RepoNumbers(repository, details)
    }
}

/** `Public`, `Private archive`, `Public template` and so on, worded like the label next to the name on github.com. */
private fun RepoOverviewQuery.Repository.kind(): String {
    val visibility = when (visibility) {
        RepositoryVisibility.PRIVATE -> "Private"
        RepositoryVisibility.INTERNAL -> "Internal"
        else -> "Public"
    }
    return when {
        isArchived -> "$visibility archive"
        isTemplate -> "$visibility template"
        mirrorUrl != null -> "$visibility mirror"
        else -> visibility
    }
}

@Composable
private fun RepoOrigin(repository: RepoOverviewQuery.Repository) {
    val navigator = LocalNavigator.current
    repository.parent?.let { parent ->
        val id = RepoId(parent.owner.login, parent.name)
        OriginLine("forked from", "$id", Octicons.RepoForked16) { navigator.navigate(Route.Repo(id)) }
    }
    repository.templateRepository?.let { template ->
        val id = RepoId(template.owner.login, template.name)
        OriginLine("generated from", "$id", Octicons.RepoTemplate16) { navigator.navigate(Route.Repo(id)) }
    }
    repository.mirrorUrl?.let { url -> OriginLine("mirrored from", url, Octicons.Mirror16) { navigator.openUrl(url) } }
}

@Composable
private fun OriginLine(prefix: String, target: String, icon: ImageVector, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    Row(Modifier.clip(PrimerShape).clickable(onClick = onClick), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Octicon(icon, null, tint = colors.muted, size = 14.dp)
        val text = buildAnnotatedString {
            append("$prefix ")
            withStyle(SpanStyle(color = colors.link)) { append(target) }
        }
        Text(text, style = PrimerTheme.typography.bodySmall, color = colors.muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}

@Composable
private fun Website(url: String) {
    val navigator = LocalNavigator.current
    val address = if ("://" in url) url else "https://$url"
    Row(
        Modifier.clip(PrimerShape).clickable { navigator.openUrl(address) }.padding(vertical = 2.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Link16, null, tint = PrimerTheme.colors.foreground.muted)
        Text(
            url.substringAfter("://").removePrefix("www.").trimEnd('/'),
            color = PrimerTheme.colors.foreground.link,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Topics(topics: List<String>) {
    val navigator = LocalNavigator.current
    var expanded by remember { mutableStateOf(false) }
    // One hidden topic would take as much room as the button that reveals it.
    val visible = if (expanded || topics.size <= COLLAPSED_TOPICS + 1) topics else topics.take(COLLAPSED_TOPICS)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        visible.forEach { topic -> TopicTag(topic, { navigator.navigate(Route.Topic(topic)) }) }
        if (visible.size < topics.size) TopicTag("+${topics.size - visible.size}", { expanded = true })
    }
}

@Composable
private fun RepoNumbers(repository: RepoOverviewQuery.Repository, state: LoadState<RepoDetailsQuery.Repository>) {
    val navigator = LocalNavigator.current
    val repo = repository.id()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Number(repository.stargazerCount, "star", Octicons.Star16) { navigator.navigate(Route.Stargazers(repo)) }
        Number(repository.forkCount, "fork", Octicons.RepoForked16) { navigator.navigate(Route.Forks(repo)) }
        Number(repository.watchers.totalCount, "watching", Octicons.Eye16, plural = "watching") { navigator.navigate(Route.Watchers(repo)) }
        // Keeps the room, so that nothing below moves when the numbers arrive.
        if (state is LoadState.Loading) repeat(2) { NumberPlaceholder() }
        state.valueOrNull?.let { details ->
            Number(
                details.branches?.totalCount ?: 0, "branch", Octicons.GitBranch16, plural = "branches",
            ) { navigator.navigate(Route.Branches(repo)) }
            Number(details.tags?.totalCount ?: 0, "tag", Octicons.Tag16) { navigator.navigate(Route.Tags(repo)) }
        }
    }
}

@Composable
private fun Number(count: Int, singular: String, icon: ImageVector, plural: String = "${singular}s", onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    Row(
        Modifier.clip(PrimerShape).clickable(onClick = onClick).heightIn(min = 36.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(icon, null, tint = colors.muted)
        val text = buildAnnotatedString {
            withStyle(SpanStyle(color = colors.default, fontWeight = FontWeight.SemiBold)) { append(formatCount(count)) }
            append(" ${if (count == 1) singular else plural}")
        }
        Text(text, color = colors.muted)
    }
}

@Composable
private fun NumberPlaceholder() = Box(Modifier.height(36.dp), Alignment.Center) { SkeletonText(width = 80.dp) }

/** Stands in for the screen while the repository loads for the first time. */
@Composable
internal fun RepoPlaceholder() {
    Column(Modifier.padding(top = 16.dp)) {
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.size(28.dp))
                SkeletonBox(Modifier.width(140.dp).height(22.dp))
            }
            SkeletonBox(Modifier.fillMaxWidth(0.9f).height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) { SkeletonBox(Modifier.width(72.dp).height(26.dp), CircleShape) }
            }
            SkeletonText(width = 240.dp)
            SkeletonBox(Modifier.fillMaxWidth().height(38.dp), PrimerShape)
        }
        SkeletonList(Modifier.padding(top = 16.dp), avatar = false)
    }
}
