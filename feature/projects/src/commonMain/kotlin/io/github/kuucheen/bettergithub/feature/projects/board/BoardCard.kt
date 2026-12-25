package io.github.kuucheen.bettergithub.feature.projects.board

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.textOf
import io.github.kuucheen.bettergithub.feature.projects.shared.FieldValueView
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent
import kotlinx.datetime.number

/** What is shown elsewhere on a card, or says nothing there. */
private val hiddenOnCards = setOf(FieldType.TITLE, FieldType.ASSIGNEES, FieldType.REPOSITORY)

/** The fields of a card below its title. */
internal fun ViewContent.cardFields(): List<ProjectField> =
    visibleFields.filter { it.type !in hiddenOnCards && it.id != columnField?.id && it.id != groupField?.id }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardCard(item: ProjectItem, fields: List<ProjectField>, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    val colors = PrimerTheme.colors
    Column(
        modifier.fillMaxWidth().clip(PrimerShape).background(colors.background.default).border(1.dp, colors.border.default, PrimerShape)
            .clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ItemIcon(item)
            Text(
                item.reference,
                Modifier.weight(1f),
                style = PrimerTheme.typography.caption,
                color = colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AvatarStack(item.assignees.mapNotNull { it.avatarUrl })
        }
        Text(titleText(item.title), style = PrimerTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        val values = fields.mapNotNull { field -> item.valueOf(field)?.let { field to it } }
        if (values.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                values.forEach { (field, value) -> CardValue(field, value) }
            }
        }
    }
}

/** Numbers and dates mean little without the name of their field. */
@Composable
private fun CardValue(field: ProjectField, value: FieldValue) {
    if (value is FieldValue.Number || value is FieldValue.Date || value is FieldValue.Time) {
        val muted = PrimerTheme.colors.foreground.muted
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${field.name}:", style = PrimerTheme.typography.caption, color = muted, maxLines = 1)
            Text(field.textOf(value), style = PrimerTheme.typography.caption, maxLines = 1)
        }
    } else {
        FieldValueView(field, value, singleLine = value !is FieldValue.Labels)
    }
}

/** `mobile #12`, or what kind of item it is. */
internal val ProjectItem.reference: String
    get() = when {
        repo != null -> "${repo.name} #$number"
        kind == ItemKind.Redacted -> "Private"
        else -> "Draft"
    }

@Composable
internal fun ItemIcon(item: ProjectItem, modifier: Modifier = Modifier) {
    if (item.kind == ItemKind.Redacted) {
        Octicon(Octicons.Lock16, "Private", modifier, tint = PrimerTheme.colors.foreground.muted)
    } else {
        StateIcon(item.state, modifier)
    }
}
