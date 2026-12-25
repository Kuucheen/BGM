package io.github.kuucheen.bettergithub.feature.projects.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.item.TextDialog
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.SortKey
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.model.byId
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectModel
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectScreenState
import io.github.kuucheen.bettergithub.feature.projects.shared.icon
import io.github.kuucheen.bettergithub.feature.projects.shared.title
import io.github.kuucheen.bettergithub.feature.projects.shared.viewLayouts

/** The menu behind the arrow of a view tab on github.com: layout, fields, grouping, sorting and so on. */
@Composable
internal fun ViewOptionsSheet(screen: ProjectScreenState, model: ProjectModel, onDismiss: () -> Unit) {
    val view = screen.view
    var choosing by remember { mutableStateOf<ViewOption?>(null) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val change = { new: ViewArrangement -> model.changeView(view.copy(arrangement = new)) }
    BottomSheet(onDismiss, view.name) {
        SegmentedControl(
            viewLayouts.map { it.title },
            viewLayouts.indexOf(view.layout),
            { model.changeView(view.copy(layout = viewLayouts[it])) },
            Modifier.padding(16.dp),
        )
        ViewOption.entries.filter { view.layout in it.layouts }.forEach { option ->
            NavigationRow(option.title, option.icon, { choosing = option }, value = option.describe(screen))
        }
        Text(
            "GitHub lets apps save the layout, filter and fields of a view. Everything else you change here is remembered on this device.",
            Modifier.padding(16.dp),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
        Divider()
        if (screen.isRearranged) ActionListItem("Reset to saved view", icon = Octicons.Undo16, onClick = { model.resetView(view) })
        if (screen.project.canUpdate && view.id.isNotEmpty()) {
            ActionListItem("Rename view", icon = Octicons.Pencil16, onClick = { renaming = true })
            if (screen.views.size > 1) ActionListItem("Delete view", icon = Octicons.Trash16, danger = true, onClick = { deleting = true })
        }
    }
    choosing?.let { option -> OptionPanel(option, screen, model, change) { choosing = null } }
    if (renaming) {
        TextDialog("Rename view", view.name, { renaming = false }, required = true) { model.saveView(screen.savedView.copy(name = it)) }
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete view?",
            text = "\"${view.name}\" will be deleted for everybody. The items stay in the project.",
            confirmText = "Delete",
            onConfirm = {
                onDismiss()
                model.deleteView(view)
            },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

private val allLayouts = viewLayouts.toSet()

private enum class ViewOption(val title: String, val icon: ImageVector, val layouts: Set<ViewLayout> = allLayouts) {
    Fields("Fields", Octicons.Note16, setOf(ViewLayout.TABLE_LAYOUT, ViewLayout.BOARD_LAYOUT)),
    Columns("Column by", Octicons.Columns16, setOf(ViewLayout.BOARD_LAYOUT)),
    Group("Group by", Octicons.Rows16),
    Sort("Sort by", Octicons.ArrowSwitch16),
    Slice("Slice by", Octicons.Filter16),
    Sums("Field sum", Octicons.Number16),
    Start("Start date", Octicons.Calendar16, setOf(ViewLayout.ROADMAP_LAYOUT)),
    Target("Target date", Octicons.Calendar16, setOf(ViewLayout.ROADMAP_LAYOUT)),
    ;

    fun describe(screen: ProjectScreenState): String {
        val content = screen.content
        return when (this) {
            Fields -> "${content.visibleFields.size} visible"
            Columns -> content.columnField?.name
            Group -> content.groupField?.name
            Sort -> screen.view.arrangement.sortBy.firstOrNull()?.let { key ->
                screen.project.fields.byId(key.fieldId)?.name?.plus(if (key.descending) " (descending)" else "")
            } ?: "Manual"
            Slice -> content.sliceField?.name
            Sums -> content.sumFields.joinToString(", ") { it.name }.ifEmpty { null }
            Start -> content.startField?.name
            Target -> content.targetField?.name
        } ?: "None"
    }
}

@Composable
private fun OptionPanel(
    option: ViewOption,
    screen: ProjectScreenState,
    model: ProjectModel,
    change: (ViewArrangement) -> Unit,
    onDismiss: () -> Unit,
) {
    val view = screen.view
    val arrangement = view.arrangement
    val fields = screen.project.fields
    val content = screen.content
    val dates = fields.filter { it.type == FieldType.DATE || it.type == FieldType.ITERATION }
    when (option) {
        ViewOption.Fields -> FieldsPanel(option.title, fields, content.visibleFields, onDismiss) { chosen ->
            val ids = chosen.map { it.id }
            // Fields that were visible before keep their place.
            model.changeView(view.copy(visibleFields = view.visibleFields.filter { it in ids } + (ids - view.visibleFields.toSet())))
        }
        ViewOption.Sums -> FieldsPanel(
            option.title, fields.filter { it.type == FieldType.NUMBER }, content.sumFields, onDismiss,
        ) { chosen ->
            change(arrangement.copy(sums = chosen.map { it.id }.toSet()))
        }
        ViewOption.Columns -> FieldPanel(option.title, fields.filter { it.type in columnTypes }, content.columnField, null, onDismiss) {
            change(arrangement.copy(columnsBy = it?.id))
        }
        ViewOption.Group -> FieldPanel(
            option.title, fields.filter { it.type in groupableTypes }, content.groupField, "No grouping", onDismiss,
        ) {
            change(arrangement.copy(groupBy = it?.id))
        }
        ViewOption.Slice -> FieldPanel(
            option.title, fields.filter { it.type in sliceableTypes }, content.sliceField, "No slicing", onDismiss,
        ) {
            change(arrangement.copy(sliceBy = it?.id))
        }
        ViewOption.Sort -> SortPanel(
            fields, arrangement.sortBy.firstOrNull(), onDismiss,
        ) { change(arrangement.copy(sortBy = listOfNotNull(it))) }
        ViewOption.Start -> FieldPanel(
            option.title, dates, content.startField, null, onDismiss,
        ) { change(arrangement.copy(startField = it?.id)) }
        ViewOption.Target -> FieldPanel(
            option.title, dates, content.targetField, null, onDismiss,
        ) { change(arrangement.copy(targetField = it?.id)) }
    }
}

@Composable
private fun FieldsPanel(
    title: String,
    fields: List<ProjectField>,
    selected: List<ProjectField>,
    onDismiss: () -> Unit,
    onApply: (List<ProjectField>) -> Unit,
) = SelectPanel(
    title, fields, selected.toSet(), { onApply(it.toList()) }, onDismiss, { it.name }, emptyText = "No fields of this kind",
) { FieldName(it) }

/** [none] is the entry for no field at all, if that is possible. */
@Composable
private fun FieldPanel(
    title: String,
    fields: List<ProjectField>,
    selected: ProjectField?,
    none: String?,
    onDismiss: () -> Unit,
    onApply: (ProjectField?) -> Unit,
) = SelectPanel<ProjectField?>(
    title,
    if (none == null) fields else fields + null,
    if (none == null && selected == null) emptySet() else setOf(selected),
    { onApply(it.firstOrNull()) },
    onDismiss,
    { it?.name.orEmpty() },
    multiSelect = false,
    emptyText = "No fields of this kind",
) { field -> if (field == null) Text(none.orEmpty()) else FieldName(field) }

@Composable
private fun SortPanel(
    fields: List<ProjectField>,
    selected: SortKey?,
    onDismiss: () -> Unit,
    onApply: (SortKey?) -> Unit,
) = SelectPanel<SortKey?>(
    "Sort by",
    listOf(null) + fields.flatMap { listOf(SortKey(it.id), SortKey(it.id, descending = true)) },
    setOf(selected),
    { onApply(it.firstOrNull()) },
    onDismiss,
    { key -> fields.byId(key?.fieldId)?.name.orEmpty() },
    multiSelect = false,
) { key ->
    if (key == null) return@SelectPanel Text("Manual")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        fields.byId(key.fieldId)?.let { FieldName(it) }
        Octicon(
            if (key.descending) Octicons.SortDesc16 else Octicons.SortAsc16,
            if (key.descending) "Descending" else "Ascending",
            tint = PrimerTheme.colors.foreground.muted,
        )
    }
}

@Composable
private fun FieldName(field: ProjectField) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Octicon(field.icon, null, tint = PrimerTheme.colors.foreground.muted)
        Text(field.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
