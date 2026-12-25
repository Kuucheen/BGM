package io.github.kuucheen.bettergithub.feature.projects.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.model.textOf
import kotlinx.datetime.number

/** How github.com shows [value] in cards and tables. */
@Composable
internal fun FieldValueView(field: ProjectField, value: FieldValue, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    when (value) {
        is FieldValue.Options -> Pills(modifier, singleLine) {
            value.ids.mapNotNull(field::option).forEach { OptionPill(it.name, it.color) }
        }
        is FieldValue.Labels -> Pills(modifier, singleLine) { value.labels.forEach { IssueLabel(it.name, it.color) } }
        is FieldValue.Type -> OptionPill(value.type.name, value.type.color, modifier)
        is FieldValue.People -> Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            AvatarStack(value.people.mapNotNull { it.avatarUrl })
            ValueText(if (value.people.size > 2) "${value.people.size} people" else value.people.joinToString(" and ") { it.login })
        }
        is FieldValue.InIteration -> IconValue(field.iteration(value.id)?.title.orEmpty(), Octicons.Iterations16, modifier)
        is FieldValue.Milestone -> IconValue(value.milestone.title, Octicons.Milestone16, modifier)
        is FieldValue.Repository -> IconValue(value.repo.name, Octicons.Repo16, modifier)
        is FieldValue.Parent -> IconValue("${value.issue.title} #${value.issue.number}", null, modifier) { StateIcon(value.issue.state) }
        is FieldValue.Pulls -> Pills(modifier, singleLine) {
            value.pulls.forEach { pull -> IconValue("#${pull.number}", null) { StateIcon(pull.state) } }
        }
        is FieldValue.Progress -> Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            ProgressBar(value.completed.toFloat() / value.total, Modifier.width(56.dp), PrimerTheme.colors.background.doneEmphasis, 6.dp)
            ValueText("${value.completed} / ${value.total}")
        }
        else -> ValueText(field.textOf(value), modifier, if (singleLine) 1 else Int.MAX_VALUE)
    }
}

@Composable
internal fun ValueText(text: String, modifier: Modifier = Modifier, maxLines: Int = 1) {
    Text(text, modifier, style = PrimerTheme.typography.bodySmall, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun IconValue(text: String, icon: ImageVector?, modifier: Modifier = Modifier, leading: @Composable () -> Unit = {}) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (icon == null) leading() else Octicon(icon, null, tint = PrimerTheme.colors.foreground.muted, size = 14.dp)
        ValueText(text)
    }
}

/** A single line that cuts off what doesn't fit, or as many as needed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pills(modifier: Modifier, singleLine: Boolean, content: @Composable () -> Unit) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
    ) { content() }
}

/** An option of a select field in its color. */
@Composable
internal fun OptionPill(text: String, color: OptionColor, modifier: Modifier = Modifier) {
    val colors = color.colors()
    Text(
        text,
        modifier.background(colors.background, CircleShape).border(1.dp, colors.border.copy(alpha = PILL_BORDER_ALPHA), CircleShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = colors.foreground,
        style = PrimerTheme.typography.caption,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private const val PILL_BORDER_ALPHA = 0.5f

internal val ProjectField.icon: ImageVector
    get() = when (type) {
        FieldType.TITLE, FieldType.TEXT -> Octicons.Typography16
        FieldType.ASSIGNEES, FieldType.REVIEWERS -> Octicons.People16
        FieldType.LABELS -> Octicons.Tag16
        FieldType.MILESTONE -> Octicons.Milestone16
        FieldType.REPOSITORY -> Octicons.Repo16
        FieldType.LINKED_PULL_REQUESTS -> Octicons.GitPullRequest16
        FieldType.PARENT_ISSUE -> Octicons.IssueTrackedBy16
        FieldType.SUB_ISSUES_PROGRESS -> Octicons.IssueTracks16
        FieldType.ISSUE_TYPE -> Octicons.IssueOpened16
        FieldType.NUMBER -> Octicons.Number16
        FieldType.SINGLE_SELECT -> Octicons.SingleSelect16
        FieldType.MULTI_SELECT -> Octicons.MultiSelect16
        FieldType.ITERATION -> Octicons.Iterations16
        else -> Octicons.Calendar16
    }

internal val ViewLayout.icon: ImageVector
    get() = when (this) {
        ViewLayout.BOARD_LAYOUT -> Octicons.Project16
        ViewLayout.ROADMAP_LAYOUT -> Octicons.ProjectRoadmap16
        else -> Octicons.Table16
    }

internal val viewLayouts = listOf(ViewLayout.TABLE_LAYOUT, ViewLayout.BOARD_LAYOUT, ViewLayout.ROADMAP_LAYOUT)

internal val ViewLayout.title: String get() = rawValue.substringBefore('_').lowercase().replaceFirstChar { it.uppercase() }
