package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.LanguageDot
import io.github.kuucheen.bettergithub.core.ui.RepoSummary
import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.PinnedItems
import io.github.kuucheen.bettergithub.feature.profile.toItem

/** The repositories and gists somebody chose to show, or their most popular ones. */
@Composable
internal fun PinnedSection(profile: Profile) {
    val navigator = LocalNavigator.current
    val showcase = (profile.person?.pinnedItems ?: profile.organization!!.pinnedItems).itemShowcase
    val items = showcase.items.nodes.orEmpty().filterNotNull()
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 8.dp)) {
        SectionHeader(if (showcase.hasPinnedItems) "Pinned" else "Popular repositories") {
            if (profile.person?.isViewer == true) {
                LinkText("Customize on the web", { navigator.webUrl(Route.User(profile.login))?.let(navigator::openInBrowser) })
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max).padding(horizontal = 16.dp),
            Arrangement.spacedBy(12.dp),
        ) {
            items.forEach { item ->
                item.repoFields?.let { PinnedRepo(it.toItem().summary, profile.login) }
                item.onGist?.let { PinnedGist(it) }
            }
        }
    }
}

@Composable
private fun PinnedRepo(repo: RepoSummary, login: String) {
    val navigator = LocalNavigator.current
    PinnedCard(
        icon = if (repo.isFork) Octicons.RepoForked16 else Octicons.Repo16,
        title = if (repo.repo.owner == login) repo.repo.name else "${repo.repo}",
        description = repo.description,
        onClick = { navigator.navigate(Route.Repo(repo.repo)) },
    ) {
        repo.language?.let { LanguageDot(it, repo.languageColor) }
        if (repo.stars > 0) IconText(formatCount(repo.stars), Octicons.Star16)
        if (repo.forks > 0) IconText(formatCount(repo.forks), Octicons.RepoForked16)
    }
}

@Composable
private fun PinnedGist(gist: PinnedItems.OnGist) {
    val navigator = LocalNavigator.current
    val file = gist.files?.firstOrNull()
    PinnedCard(
        icon = Octicons.CodeSquare16,
        title = file?.name ?: gist.name,
        description = gist.description,
        onClick = { navigator.navigate(Route.Gist(gist.name)) },
    ) {
        file?.language?.let { LanguageDot(it.name, it.color) }
        if (gist.stargazerCount > 0) IconText(formatCount(gist.stargazerCount), Octicons.Star16)
    }
}

@Composable
private fun PinnedCard(icon: ImageVector, title: String, description: String?, onClick: () -> Unit, facts: @Composable RowScope.() -> Unit) {
    val colors = PrimerTheme.colors
    Column(
        Modifier.width(264.dp)
            .fillMaxHeight()
            .heightIn(min = 124.dp)
            .clip(PrimerShape)
            .border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(icon, null, tint = colors.foreground.muted)
            Text(title, style = PrimerTheme.typography.titleSmall, color = colors.foreground.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!description.isNullOrBlank()) {
            Text(
                description,
                Modifier.padding(top = 6.dp, bottom = 10.dp),
                style = PrimerTheme.typography.bodySmall,
                color = colors.foreground.muted,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, content = facts)
    }
}
