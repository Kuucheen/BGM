package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.FormPage
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.optionColors
import io.github.kuucheen.bettergithub.feature.projects.model.today
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectAdmin
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectModel
import io.github.kuucheen.bettergithub.feature.projects.shared.OptionDot
import io.github.kuucheen.bettergithub.feature.projects.shared.icon
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus

@Composable
internal fun FieldsPage(project: Project, model: ProjectModel, onClose: () -> Unit) {
    var editing by remember { mutableStateOf<ProjectField?>(null) }
    var deleting by remember { mutableStateOf<ProjectField?>(null) }
    val running by model.running.collectAsStateWithLifecycle()
    editing?.let { field ->
        return FieldForm(field, ProjectAdmin.KEY in running, { editing = null }) { model.admin.saveField(it) { editing = null } }
    }
    val (own, other) = project.fields.partition { it.isOwnedByProject }
    Column(Modifier.fillMaxSize()) {
        TopBar("Fields", subtitle = project.summary.title, onBack = onClose) {
            IconButton(Octicons.Plus24, "New field", { editing = ProjectField("", "", FieldType.TEXT) })
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (own.isEmpty()) item { Blankslate(
                "No custom fields", description = "Add priorities, estimates, dates or iterations.", icon = Octicons.Rows24,
            ) }
            items(own, key = { it.id }) { field ->
                val menu = listOf(
                    MenuItem("Edit", Octicons.Pencil16) { editing = field },
                    MenuItem("Delete", Octicons.Trash16, danger = true) { deleting = field },
                )
                ActionListItem(
                    field.name,
                    description = field.summary,
                    icon = field.icon,
                    onClick = { editing = field },
                    trailing = { ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Options for ${field.name}") } },
                )
                Divider()
            }
            item(key = "other") { SectionHeader("Built-in and organization fields") }
            items(other, key = { it.id }) { field -> ActionListItem(field.name, icon = field.icon) }
        }
    }
    deleting?.let { field ->
        ConfirmDialog(
            "Delete ${field.name}?", "Its values will be removed from all items. This can't be undone.", "Delete field",
            { model.admin.deleteField(field) }, { deleting = null }, danger = true,
        )
    }
}

internal val FieldType.title: String get() = rawValue.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

private val ProjectField.summary: String
    get() = when {
        options.isNotEmpty() -> "${type.title}: ${options.joinToString(", ") { it.name }}"
        iterations.isNotEmpty() -> "${type.title}, ${plural(iterationDuration, "day")} each"
        else -> type.title
    }

/** Creates a field when [initial] has no id yet. The type of a field can't be changed later. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldForm(initial: ProjectField, saving: Boolean, onClose: () -> Unit, onSave: (ProjectField) -> Unit) {
    var field by remember { mutableStateOf(initial) }
    val isNew = initial.id.isEmpty()
    val names = listOf(field.name) + field.options.map { it.name } + field.iterations.map { it.title }
    val isComplete = names.all { it.isNotBlank() } && (!field.hasOptions || field.options.isNotEmpty())
    val removed = initial.options.filter { old -> field.options.none { it.id == old.id } }.map { it.name } +
        initial.iterations.filter { old -> field.iterations.none { it.id == old.id } }.map { it.title }
    var confirming by remember { mutableStateOf(false) }
    val save = { onSave(field.copy(name = field.name.trim())) }
    if (confirming) {
        ConfirmDialog(
            "Remove ${removed.joinToString(", ") { "\"$it\"" }}?",
            "Items that have ${if (removed.size == 1) "this value" else "one of these values"} will lose it. This can't be undone.",
            "Save and remove",
            save,
            { confirming = false },
            danger = true,
        )
    }
    FormPage(
        if (isNew) "New field" else "Edit field",
        "Save",
        { if (!isNew && removed.isNotEmpty()) confirming = true else save() },
        onClose,
        canSubmit = isComplete && (isNew || field != initial),
        submitting = saving,
    ) {
        FormField("Field name", required = true) { TextInput(field.name, { field = field.copy(name = it) }, Modifier.fillMaxWidth()) }
        if (isNew) {
            FormField("Field type") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProjectField.customTypes.forEach { type ->
                        FilterChip(type.title, type == field.type, { field = field.withType(type) }, dropdown = false)
                    }
                }
            }
        }
        if (field.hasOptions) OptionsEditor(field.options) { field = field.copy(options = it) }
        if (field.type == FieldType.ITERATION) IterationsEditor(field) { field = it }
    }
}

private const val FIRST_ITERATIONS = 3

private fun ProjectField.withType(type: FieldType): ProjectField {
    val empty = copy(type = type, options = emptyList(), iterations = emptyList())
    return when (type) {
        FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT -> empty.copy(options = listOf(FieldOption("", "")))
        FieldType.ITERATION -> (1..FIRST_ITERATIONS).fold(empty) { field, _ -> field.withNextIteration() }
        else -> empty
    }
}

/** Adds an iteration that starts when the last one ends. */
internal fun ProjectField.withNextIteration(): ProjectField {
    val start = iterations.lastOrNull()?.endDate?.plus(1, DateTimeUnit.DAY) ?: today()
    return copy(iterations = iterations + Iteration("", "Iteration ${iterations.size + 1}", start, iterationDuration))
}

@Composable
private fun OptionsEditor(options: List<FieldOption>, onChange: (List<FieldOption>) -> Unit) {
    var choosingColor by remember { mutableStateOf<Int?>(null) }
    fun change(index: Int, option: FieldOption) = onChange(options.mapIndexed { i, old -> if (i == index) option else old })
    FormField("Options") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            options.forEachIndexed { index, option ->
                BorderBox {
                    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clickable(onClickLabel = "Change color") { choosingColor = index }.semantics {
                                contentDescription = "Color: ${option.color.title}"
                            },
                            Alignment.Center,
                        ) { OptionDot(option.color, size = 20.dp) }
                        TextInput(
                            option.name,
                            { change(index, option.copy(name = it)) },
                            Modifier.weight(1f).padding(vertical = 6.dp),
                            placeholder = "Name",
                        )
                        val menu = listOfNotNull(
                            MenuItem("Move up", Octicons.ArrowUp16) { onChange(options.swapped(index, index - 1)) }.takeIf { index > 0 },
                            MenuItem(
                                "Move down", Octicons.ArrowDown16,
                            ) { onChange(options.swapped(index, index + 1)) }.takeIf { index < options.lastIndex },
                            MenuItem("Remove", Octicons.Trash16, danger = true) { onChange(options.filterIndexed { i, _ -> i != index }) },
                        )
                        ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Options for ${option.name}") }
                    }
                    TextInput(
                        option.description,
                        { change(index, option.copy(description = it)) },
                        Modifier.fillMaxWidth().padding(start = 48.dp, end = 12.dp, bottom = 10.dp),
                        placeholder = "Description",
                    )
                }
            }
            Button(
                "Add option",
                { onChange(options + FieldOption("", "", color = optionColors[options.size % optionColors.size])) },
                leadingIcon = Octicons.Plus16,
            )
        }
    }
    choosingColor?.let { index ->
        BottomSheet({ choosingColor = null }, "Color") {
            optionColors.forEach { color ->
                ActionListItem(
                    onClick = {
                        change(index, options[index].copy(color = color))
                        choosingColor = null
                    },
                    selected = options[index].color == color,
                    leading = { OptionDot(color, size = 20.dp) },
                ) { Text(color.title) }
            }
        }
    }
}

private val OptionColor.title: String get() = rawValue.lowercase().replaceFirstChar { it.uppercase() }

private fun <T> List<T>.swapped(a: Int, b: Int): List<T> = toMutableList().also {
    it[a] = this[b]
    it[b] = this[a]
}

private const val MAX_ITERATION_DAYS = 365

@Composable
private fun IterationsEditor(field: ProjectField, onChange: (ProjectField) -> Unit) {
    fun change(index: Int, iteration: Iteration) =
        onChange(field.copy(iterations = field.iterations.mapIndexed { i, old -> if (i == index) iteration else old }))
    var days by remember { mutableStateOf("${field.iterationDuration}") }
    fun valid(text: String) = text.toIntOrNull()?.takeIf { it in 1..MAX_ITERATION_DAYS }
    FormField("Days of new iterations") {
        TextInput(
            days,
            { text ->
                days = text
                valid(text)?.let { onChange(field.copy(iterationDuration = it)) }
            },
            Modifier.fillMaxWidth(),
            isError = valid(days) == null,
            keyboardType = KeyboardType.Number,
        )
    }
    FormField("Iterations") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            field.iterations.forEachIndexed { index, iteration ->
                BorderBox {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextInput(
                            iteration.title, { change(index, iteration.copy(title = it)) }, Modifier.weight(1f).padding(vertical = 6.dp),
                        )
                        IconButton(Octicons.Trash16, "Remove ${iteration.title}", {
                            onChange(field.copy(iterations = field.iterations.filterIndexed { i, _ -> i != index }))
                        }, iconSize = 16.dp)
                    }
                    Row(
                        Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        Arrangement.spacedBy(8.dp),
                        Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            DateButton("First day", iteration.startDate) { if (it != null) change(index, iteration.copy(startDate = it)) }
                        }
                        Text(
                            plural(iteration.duration, "day"),
                            style = PrimerTheme.typography.bodySmall,
                            color = PrimerTheme.colors.foreground.muted,
                        )
                    }
                }
            }
            Button("Add iteration", { onChange(field.withNextIteration()) }, leadingIcon = Octicons.Plus16)
        }
    }
}
