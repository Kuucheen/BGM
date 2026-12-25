package io.github.kuucheen.bettergithub.feature.profile.overview

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.CounterLabel
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.TimelineItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LanguageDot
import io.github.kuucheen.bettergithub.core.ui.titleText

@Composable
internal fun ActivityMonthView(month: ActivityMonth) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(Modifier.padding(top = 8.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(month.start.month.fullName, style = PrimerTheme.typography.caption, fontWeight = FontWeight.SemiBold)
            Text("${month.start.year}", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
            Divider(Modifier.weight(1f))
        }
        month.entries.forEach { entry ->
            TimelineItem(entry.icon) {
                Text(entry.headline)
                ActivityDetails(entry)
            }
        }
    }
}

private val ActivityEntry.icon: ImageVector
    get() = when (this) {
        is ActivityEntry.Commits -> Octicons.RepoPush16
        is ActivityEntry.NewRepos -> Octicons.Repo16
        is ActivityEntry.Popular -> kind.icon
        is ActivityEntry.Subjects -> kind.icon
        is ActivityEntry.Joined -> Octicons.MarkGithub16
        is ActivityEntry.Private -> Octicons.Lock16
    }

private val SubjectKind.icon: ImageVector
    get() = when (this) {
        SubjectKind.Pull -> Octicons.GitPullRequest16
        SubjectKind.Issue -> Octicons.IssueOpened16
        SubjectKind.Review -> Octicons.Eye16
    }

@Composable
private fun ActivityDetails(entry: ActivityEntry) {
    val navigator = LocalNavigator.current
    when (entry) {
        is ActivityEntry.Commits -> {
            val most = entry.repos.maxOfOrNull { it.commits } ?: 1
            entry.repos.forEach { CommitsRow(it, it.commits.toFloat() / most) }
        }
        is ActivityEntry.NewRepos -> entry.repos.forEach { repo ->
            ActivityRow({ navigator.navigate(Route.Repo(repo.repo)) }) {
                Octicon(if (repo.isFork) Octicons.RepoForked16 else Octicons.Repo16, null, tint = PrimerTheme.colors.foreground.muted)
                RepoName(repo.repo, Modifier.weight(1f))
                repo.language?.let { LanguageDot(it.name, it.color) }
            }
        }
        is ActivityEntry.Popular -> SubjectLine(entry.kind, entry.subject)
        is ActivityEntry.Subjects -> entry.groups.forEach { group -> SubjectGroupView(entry.kind, group, startsOpen = entry.groups.size == 1) }
        is ActivityEntry.Joined, is ActivityEntry.Private -> Unit
    }
}

@Composable
private fun CommitsRow(repo: ActivityEntry.Commits.Repo, share: Float) {
    val navigator = LocalNavigator.current
    ActivityRow({ navigator.navigate(Route.Commits(repo.repo)) }) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepoName(repo.repo, Modifier.weight(1f))
                Text(plural(repo.commits, "commit"), style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
            }
            ProgressBar(share, height = 6.dp)
        }
    }
}

@Composable
private fun SubjectGroupView(kind: SubjectKind, group: SubjectGroup, startsOpen: Boolean) {
    var isOpen by rememberSaveable { mutableStateOf(startsOpen) }
    ActivityRow({ isOpen = !isOpen }) {
        RepoName(group.repo, Modifier.weight(1f))
        CounterLabel(group.total)
        Octicon(if (isOpen) Octicons.ChevronDown16 else Octicons.ChevronRight16, if (isOpen) "Collapse" else "Expand", tint = PrimerTheme.colors.foreground.muted)
    }
    if (!isOpen) return
    group.subjects.forEach { SubjectLine(kind, it) }
    val hidden = group.total - group.subjects.size
    if (hidden > 0) Text("and ${formatNumber(hidden)} more", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
}

@Composable
private fun SubjectLine(kind: SubjectKind, subject: ActivitySubject) {
    val navigator = LocalNavigator.current
    val open = { navigator.navigate(if (kind == SubjectKind.Issue) Route.Issue(subject.repo, subject.number) else Route.Pull(subject.repo, subject.number)) }
    ActivityRow(open) {
        StateIcon(subject.state)
        Column(Modifier.weight(1f)) {
            Text(titleText(subject.title), style = PrimerTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val caption = PrimerTheme.typography.caption
                Text("#${subject.number} · ${subject.at.formatDate()}", style = caption, color = PrimerTheme.colors.foreground.muted)
                if (subject.additions + subject.deletions > 0) {
                    Text("+${formatNumber(subject.additions)}", style = caption, color = PrimerTheme.colors.foreground.success)
                    Text("−${formatNumber(subject.deletions)}", style = caption, color = PrimerTheme.colors.foreground.danger)
                }
            }
        }
    }
}

@Composable
private fun RepoName(repo: RepoId, modifier: Modifier = Modifier) = Text(
    "$repo",
    modifier,
    style = PrimerTheme.typography.bodySmall,
    color = PrimerTheme.colors.foreground.accent,
    maxLines = 1,
    overflow = TextOverflow.MiddleEllipsis,
)

@Composable
private fun ActivityRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(PrimerShape).clickable(onClick = onClick).heightIn(min = 44.dp).padding(vertical = 4.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
        content,
    )
}
