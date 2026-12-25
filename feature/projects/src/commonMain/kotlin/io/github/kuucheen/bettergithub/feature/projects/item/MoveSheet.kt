package io.github.kuucheen.bettergithub.feature.projects.item

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.project.ItemsController
import io.github.kuucheen.bettergithub.feature.projects.shared.OptionDot

/** The alternative to dragging a card: choose its column from a list. */
@Composable
internal fun MoveSheet(item: ProjectItem, field: ProjectField, items: ItemsController, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val close = { block: () -> Unit ->
        block()
        onDismiss()
    }
    BottomSheet(onDismiss, item.title) {
        if (item.canEdit(field)) {
            SectionHeader("Move to column")
            field.options.forEach { option ->
                val value = FieldValue.Options(option.id)
                ActionListItem(
                    onClick = { close { items.setValue(item, field, value) } },
                    selected = item.valueOf(field) == value,
                    leading = { OptionDot(option.color) },
                ) { Text(option.name) }
            }
            field.iterations.filter { !it.isCompleted }.forEach { iteration ->
                val value = FieldValue.InIteration(iteration.id)
                ActionListItem(
                    iteration.title,
                    icon = Octicons.Iterations16,
                    selected = item.valueOf(field) == value,
                    onClick = { close { items.setValue(item, field, value) } },
                )
            }
            ActionListItem(
                "No ${field.name}",
                icon = Octicons.CircleSlash16,
                selected = item.valueOf(field) == null,
                onClick = { close { items.setValue(item, field, null) } },
            )
            Divider()
        }
        ActionListItem("Move to top", icon = Octicons.MoveToTop16, onClick = { close { items.move(item, null) } })
        ActionListItem(
            "Move to bottom",
            icon = Octicons.MoveToBottom16,
            onClick = { close { items.state.value.items.lastOrNull()?.let { items.move(item, it.id) } } },
        )
        ActionListItem("Show details", icon = Octicons.Note16, onClick = { close(onOpen) })
        ActionListItem("Archive", icon = Octicons.Archive16, onClick = { close { items.archive(item) } })
    }
}
