package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import kotlin.time.Instant

/** A small icon with muted text, as used for metadata below titles. */
@Composable
fun IconText(text: String, icon: ImageVector?, modifier: Modifier = Modifier, color: Color = PrimerTheme.colors.foreground.muted, iconColor: Color = color) {
    Row(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        if (icon != null) Octicon(icon, null, tint = iconColor, size = 14.dp)
        Text(text, style = PrimerTheme.typography.caption, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The dot in a language's color followed by its name. [hex] has the form `#A97BFF`. */
@Composable
fun LanguageDot(name: String, hex: String?, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
        Box(Modifier.size(11.dp).background(parseHexColor(hex) ?: PrimerTheme.colors.foreground.muted, CircleShape))
        Text(name, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
    }
}

fun parseHexColor(hex: String?): Color? =
    hex?.removePrefix("#")?.takeIf { it.length == 6 }?.toLongOrNull(16)?.let { Color(0xFF000000 or it) }

@Immutable
data class RepoSummary(
    val repo: RepoId,
    val description: String?,
    val isPrivate: Boolean = false,
    val isFork: Boolean = false,
    val isArchived: Boolean = false,
    val language: String? = null,
    val languageColor: String? = null,
    val stars: Int = 0,
    val forks: Int = 0,
    val updatedAt: Instant? = null,
    val ownerAvatarUrl: String? = null,
    val forkedFrom: RepoId? = null,
)

/** A repository in a list. Without [showOwner] only the name is shown, for lists that belong to one owner. */
@Composable
fun RepoRow(
    repo: RepoSummary,
    modifier: Modifier = Modifier,
    showOwner: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val navigator = LocalNavigator.current
    ActionListItem(
        modifier = modifier,
        onClick = onClick ?: { navigator.navigate(Route.Repo(repo.repo)) },
        leading = repo.ownerAvatarUrl?.takeIf { showOwner }?.let { { Avatar(it, null, size = 32.dp, square = true) } },
        trailing = trailing,
        verticalAlignment = Alignment.Top,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (showOwner) "${repo.repo}" else repo.repo.name,
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (repo.isPrivate) Label("Private", variant = LabelVariant.Muted)
            if (repo.isArchived) Label("Archived", variant = LabelVariant.Attention)
        }
        repo.forkedFrom?.let {
            Text("Forked from $it", style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!repo.description.isNullOrBlank()) {
            Text(
                repo.description,
                Modifier.padding(top = 2.dp),
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(14.dp), Arrangement.spacedBy(4.dp)) {
            repo.language?.let { LanguageDot(it, repo.languageColor) }
            if (repo.stars > 0) IconText(formatCount(repo.stars), Octicons.Star16)
            if (repo.forks > 0) IconText(formatCount(repo.forks), Octicons.RepoForked16)
            repo.updatedAt?.let { IconText("Updated ${it.relativeTime()}", null) }
        }
    }
}

@Immutable
data class UserSummary(
    val login: String,
    val name: String?,
    val avatarUrl: String,
    val bio: String? = null,
    val isOrganization: Boolean = false,
)

/** A person or organization in a list. */
@Composable
fun UserRow(user: UserSummary, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        modifier = modifier,
        onClick = onClick ?: { navigator.navigate(Route.User(user.login)) },
        leading = { Avatar(user.avatarUrl, null, size = 40.dp, square = user.isOrganization) },
        trailing = trailing,
    ) {
        Text(user.name?.ifBlank { null } ?: user.login, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!user.name.isNullOrBlank()) Text(user.login, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
        if (!user.bio.isNullOrBlank()) {
            Text(user.bio.trim(), style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Immutable
data class LabelInfo(val name: String, val color: String)

/** The commit status shown next to commits and pull requests. */
enum class CheckState { Success, Failure, Pending, Neutral, Skipped, Cancelled, ActionRequired, Queued }

@Composable
fun CheckState.icon(): Pair<ImageVector, Color> {
    val colors = PrimerTheme.colors.foreground
    return when (this) {
        CheckState.Success -> Octicons.CheckCircleFill16 to colors.success
        CheckState.Failure -> Octicons.XCircleFill16 to colors.danger
        CheckState.Pending -> Octicons.DotFill16 to colors.attention
        CheckState.Neutral -> Octicons.SquareFill16 to colors.muted
        CheckState.Skipped -> Octicons.Skip16 to colors.muted
        CheckState.Cancelled -> Octicons.Stop16 to colors.muted
        CheckState.ActionRequired -> Octicons.Alert16 to colors.attention
        CheckState.Queued -> Octicons.Circle16 to colors.attention
    }
}

@Composable
fun CheckIcon(state: CheckState, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val (icon, color) = state.icon()
    Octicon(icon, state.name, modifier, color, size)
}

/** An issue, pull request or discussion in a list. */
@Immutable
data class SubjectSummary(
    val repo: RepoId,
    val number: Int,
    val title: String,
    val state: SubjectState,
    /** The line below the title, such as `octocat opened 3 days ago`. */
    val subtitle: String,
    val labels: List<LabelInfo> = emptyList(),
    val commentCount: Int = 0,
    val assigneeAvatars: List<String> = emptyList(),
    val checks: CheckState? = null,
    val isUnread: Boolean = false,
)

/** An issue or pull request in a list. [showRepo] adds `owner/name` for lists across repositories. [badges] stand in front of the labels. */
@Composable
fun SubjectRow(
    subject: SubjectSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showRepo: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onLabelClick: ((String) -> Unit)? = null,
    badges: (@Composable () -> Unit)? = null,
    extra: (@Composable RowScope.() -> Unit)? = null,
) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
        verticalAlignment = Alignment.Top,
        leading = { StateIcon(subject.state, Modifier.padding(top = 2.dp)) },
    ) {
        if (showRepo) Text("${subject.repo} #${subject.number}", style = PrimerTheme.typography.caption, color = muted, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(titleText(subject.title), Modifier.weight(1f, fill = false), style = PrimerTheme.typography.titleSmall)
            subject.checks?.let { CheckIcon(it, Modifier.padding(top = 3.dp), 14.dp) }
        }
        if (subject.labels.isNotEmpty() || badges != null) {
            FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) {
                badges?.invoke()
                subject.labels.forEach { label -> IssueLabel(label.name, label.color, onClick = onLabelClick?.let { { it(label.name) } }) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(
                if (showRepo) subject.subtitle else "#${subject.number} ${subject.subtitle}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.caption,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            extra?.invoke(this)
            if (subject.commentCount > 0) IconText(formatCount(subject.commentCount), Octicons.Comment16)
            if (subject.assigneeAvatars.isNotEmpty()) AvatarStack(subject.assigneeAvatars)
        }
    }
}

/** `octocat` in bold with the avatar in front, leading to the profile. */
@Composable
fun UserLink(login: String, avatarUrl: String?, modifier: Modifier = Modifier, avatarSize: Dp = 20.dp) {
    val navigator = LocalNavigator.current
    Row(modifier.clickable { navigator.navigate(Route.User(login)) }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (avatarUrl != null) Avatar(avatarUrl, null, size = avatarSize)
        Text(login, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Label and value next to each other in detail screens. */
@Composable
fun DetailRow(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp)) {
        Text(label, style = PrimerTheme.typography.caption, fontWeight = FontWeight.SemiBold, color = PrimerTheme.colors.foreground.muted)
        content()
    }
}
