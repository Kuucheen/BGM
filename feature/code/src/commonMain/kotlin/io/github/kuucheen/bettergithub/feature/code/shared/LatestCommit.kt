package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.CheckIcon
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.names

/** The bar above files and folders that shows their last commit and leads to their history. */
@Composable
fun LatestCommit(location: Location, commit: CommitSummary, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.background.muted)
            .clickable(onClickLabel = "Show commit") { navigator.navigate(Route.Commit(location.repo, commit.sha)) }
            .heightIn(min = 44.dp)
            .padding(start = 16.dp, end = 4.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        AvatarStack(commit.authors.mapNotNull { it.avatarUrl }, size = 20.dp)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(commit.authors.names()) }
                withStyle(SpanStyle(color = colors.foreground.muted)) { append("  ${commit.headline}") }
            },
            Modifier.weight(1f),
            style = PrimerTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        commit.checks?.let { CheckIcon(it, size = 14.dp) }
        Text(commit.date.shortRelativeTime(), style = PrimerTheme.typography.caption, color = colors.foreground.muted)
        IconButton(
            Octicons.History16,
            "History",
            { navigator.navigate(Route.Commits(location.repo, location.ref, location.path.ifEmpty { null })) },
            iconSize = 16.dp,
        )
    }
}
