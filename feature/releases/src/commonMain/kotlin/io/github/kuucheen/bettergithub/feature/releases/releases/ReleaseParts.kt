package io.github.kuucheen.bettergithub.feature.releases.releases

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route

@Composable
internal fun ReleaseTitle(release: ReleaseInfo, style: TextStyle) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionContainer { Text(release.title, style = style) }
        when {
            release.isDraft -> Label("Draft", variant = LabelVariant.Danger)
            release.isPrerelease -> Label("Pre-release", variant = LabelVariant.Attention)
            release.isLatest -> Label("Latest", variant = LabelVariant.Success)
        }
        if (release.isImmutable) Label("Immutable", variant = LabelVariant.Muted)
    }
}

/** Who released it when, from which tag and commit. */
@Composable
internal fun ReleaseFacts(repo: RepoId, release: ReleaseInfo) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            release.author?.let { author ->
                Avatar(author.avatarUrl, null, onClick = { navigator.navigate(Route.User(author.login)) })
                Text(
                    author.login,
                    Modifier.weight(1f, fill = false),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text("${if (release.isDraft) "drafted" else "released"} this ${release.date.relativeTime()}", color = muted, maxLines = 1)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Fact(release.tag, Octicons.Tag16) { navigator.navigate(Route.Tree(repo, release.tag)) }
            release.commit?.let { commit ->
                Fact(release.shortCommit.orEmpty(), Octicons.GitCommit16) { navigator.navigate(Route.Commit(repo, commit)) }
            }
            if (release.isVerified) Label("Verified", Modifier.align(Alignment.CenterVertically), LabelVariant.Success)
        }
    }
}

@Composable
private fun Fact(text: String, icon: ImageVector, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    Row(
        Modifier.clip(PrimerShape).clickable(onClick = onClick).padding(vertical = 6.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(icon, null, tint = muted)
        Text(text, style = PrimerTheme.typography.codeInline, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
    }
}

/** The people mentioned in the release notes. */
@Composable
internal fun Contributors(release: ReleaseInfo, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(8.dp)) {
        Text("Contributors", style = PrimerTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarStack(release.contributors.map { it.avatarUrl }, size = 28.dp, max = 6)
            val names = release.contributors.take(3).joinToString { it.login }
            val others = release.contributorCount - minOf(3, release.contributors.size)
            Text(
                if (others > 0) "$names, and $others other${if (others == 1) "" else "s"}" else names,
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
