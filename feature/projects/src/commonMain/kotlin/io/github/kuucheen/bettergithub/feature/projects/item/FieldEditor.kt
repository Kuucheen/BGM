package io.github.kuucheen.bettergithub.feature.projects.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.AssigneePicker
import io.github.kuucheen.bettergithub.core.conversation.IssueTypePicker
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelPicker
import io.github.kuucheen.bettergithub.core.conversation.LinkedSubjectPicker
import io.github.kuucheen.bettergithub.core.conversation.MilestonePicker
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.SubjectKind
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueTypeColor
import io.github.kuucheen.bettergithub.feature.projects.api.toActor
import io.github.kuucheen.bettergithub.feature.projects.api.toLabel
import io.github.kuucheen.bettergithub.feature.projects.api.toLinked
import io.github.kuucheen.bettergithub.feature.projects.api.toPerson
import io.github.kuucheen.bettergithub.feature.projects.api.toUi
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindPeopleQuery
import io.github.kuucheen.bettergithub.feature.projects.model.FieldOption
import io.github.kuucheen.bettergithub.feature.projects.model.FieldType
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.IssueType
import io.github.kuucheen.bettergithub.feature.projects.model.Iteration
import io.github.kuucheen.bettergithub.feature.projects.model.OptionColor
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectMilestone
import io.github.kuucheen.bettergithub.feature.projects.model.formatDays
import io.github.kuucheen.bettergithub.feature.projects.model.toLocalDay
import io.github.kuucheen.bettergithub.feature.projects.model.today
import io.github.kuucheen.bettergithub.feature.projects.shared.DateSheet
import io.github.kuucheen.bettergithub.feature.projects.shared.OptionPill
import io.github.kuucheen.bettergithub.feature.projects.shared.rememberSearch
import kotlinx.datetime.number

/** Lets the user change what [item] has in [field]. [onChange] gets null when the value is cleared. */
@Composable
internal fun FieldEditor(item: ProjectItem, field: ProjectField, onChange: (FieldValue?) -> Unit, onDismiss: () -> Unit) {
    val value = item.valueOf(field)
    val repo = item.repo
    when (field.type) {
        FieldType.TITLE -> TextDialog("Edit title", item.title, required = true, onDismiss = onDismiss) { onChange(FieldValue.Text(it)) }
        FieldType.TEXT -> TextDialog(field.name, (value as? FieldValue.Text)?.text.orEmpty(), onDismiss = onDismiss) { text ->
            onChange(text.ifBlank { null }?.let(FieldValue::Text))
        }
        FieldType.NUMBER -> NumberDialog(
            field.name, (value as? FieldValue.Number)?.number, onDismiss,
        ) { onChange(it?.let(FieldValue::Number)) }
        FieldType.DATE -> DateSheet(field.name, (value as? FieldValue.Date)?.date, { onChange(it?.let(FieldValue::Date)) }, onDismiss)
        FieldType.SINGLE_SELECT, FieldType.MULTI_SELECT -> OptionPicker(field, value as? FieldValue.Options, onChange, onDismiss)
        FieldType.ITERATION -> IterationPicker(field, value as? FieldValue.InIteration, onChange, onDismiss)
        FieldType.ASSIGNEES -> {
            val onApply = { people: List<ActorUi> -> onChange(people.map { it.toPerson() }.ifEmpty { null }?.let(FieldValue::People)) }
            val selected = item.assignees.map { it.toActor() }
            if (repo == null) PeoplePicker(selected, onApply, onDismiss) else AssigneePicker(
                repo, selected, onApply, onDismiss, item.contentId,
            )
        }
        FieldType.LABELS -> if (repo != null) {
            LabelPicker(repo, item.labels.map { it.toUi() }, { labels ->
                onChange(labels.map { it.toLabel() }.ifEmpty { null }?.let(FieldValue::Labels))
            }, onDismiss)
        }
        FieldType.MILESTONE -> if (repo != null) {
            MilestonePicker(repo, item.milestone?.let { MilestoneUi(it.id, 0, it.title) }, { milestone ->
                onChange(milestone?.let { FieldValue.Milestone(ProjectMilestone(it.id, it.title, it.dueOn?.toLocalDay())) })
            }, onDismiss)
        }
        FieldType.ISSUE_TYPE -> if (repo != null) {
            val selected = item.issueType?.let { IssueTypeUi(it.id, it.name, IssueTypeColor.safeValueOf(it.color.rawValue)) }
            IssueTypePicker(repo, selected, { type ->
                onChange(type?.let { FieldValue.Type(IssueType(it.id, it.name, OptionColor.safeValueOf(it.color.rawValue))) })
            }, onDismiss)
        }
        FieldType.PARENT_ISSUE -> if (repo != null) {
            val selected = listOfNotNull(item.parent?.toUi())
            LinkedSubjectPicker(repo, SubjectKind.Issue, selected, { issues ->
                // The picker allows several, but an issue only has one parent: what was added last counts.
                val parent = (issues - selected.toSet()).lastOrNull() ?: issues.lastOrNull()
                onChange(parent?.let { FieldValue.Parent(it.toLinked()) })
            }, onDismiss)
        }
        else -> onDismiss()
    }
}

@Composable
internal fun TextDialog(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    required: Boolean = false,
    confirmText: String = "Save",
    keyboardType: KeyboardType = KeyboardType.Text,
    isValid: (String) -> Boolean = { true },
    onSave: (String) -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(text) }
    val canSave = isValid(input) && !(required && input.isBlank())
    val save = {
        onSave(input.trim())
        onDismiss()
    }
    PrimerDialog(
        title,
        onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(confirmText, save, variant = ButtonVariant.Primary, enabled = canSave)
        },
    ) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(focus) { focus.requestFocus() }
        TextInput(
            input,
            { input = it },
            Modifier.fillMaxWidth().focusRequester(focus),
            isError = !isValid(input),
            maxLines = 4,
            keyboardType = keyboardType,
            imeAction = ImeAction.Done,
            onSubmit = { if (canSave) save() },
        )
    }
}

@Composable
private fun NumberDialog(title: String, number: Double?, onDismiss: () -> Unit, onSave: (Double?) -> Unit) = TextDialog(
    title,
    number?.let { if (it % 1.0 == 0.0) "${it.toLong()}" else "$it" }.orEmpty(),
    onDismiss,
    keyboardType = KeyboardType.Decimal,
    isValid = { it.isBlank() || parseNumber(it) != null },
) { onSave(parseNumber(it)) }

/** Accepts a comma, which is what many keyboards offer for decimals. */
internal fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

@Composable
private fun OptionPicker(field: ProjectField, value: FieldValue.Options?, onChange: (FieldValue?) -> Unit, onDismiss: () -> Unit) {
    val isMulti = field.type == FieldType.MULTI_SELECT
    val selected = field.options.filter { it.id in value?.ids.orEmpty() }
    SelectPanel<FieldOption?>(
        title = field.name,
        items = if (isMulti || value == null) field.options else field.options + null,
        selected = selected.toSet(),
        onApply = { options -> onChange(options.filterNotNull().map { it.id }.ifEmpty { null }?.let { FieldValue.Options(it) }) },
        onDismiss = onDismiss,
        searchText = { it?.name.orEmpty() },
        multiSelect = isMulti,
        placeholder = "Filter options",
    ) { option ->
        if (option == null) return@SelectPanel Text("Clear", color = PrimerTheme.colors.foreground.muted)
        OptionPill(option.name, option.color)
        if (option.description.isNotBlank()) {
            Text(
                option.description,
                Modifier.padding(top = 4.dp),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
}

@Composable
private fun IterationPicker(field: ProjectField, value: FieldValue.InIteration?, onChange: (FieldValue?) -> Unit, onDismiss: () -> Unit) {
    val today = remember { today() }
    val (completed, open) = field.iterations.partition { it.isCompleted }
    val ordered = open + completed.reversed()
    SelectPanel<Iteration?>(
        title = field.name,
        items = if (value == null) ordered else ordered + null,
        selected = setOfNotNull(value?.let { field.iteration(it.id) }),
        onApply = { chosen -> onChange(chosen.firstOrNull()?.let { FieldValue.InIteration(it.id) }) },
        onDismiss = onDismiss,
        searchText = { it?.title.orEmpty() },
        multiSelect = false,
        placeholder = "Filter iterations",
    ) { iteration ->
        if (iteration == null) return@SelectPanel Text("Clear", color = PrimerTheme.colors.foreground.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(iteration.title)
            if (today in iteration) Label("Current", variant = LabelVariant.Accent)
            if (iteration.isCompleted) Label("Completed", variant = LabelVariant.Muted)
        }
        Text(
            formatDays(iteration.startDate, iteration.endDate),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

/** Finds anybody on GitHub, for drafts, which belong to no repository. */
@Composable
internal fun PeoplePicker(
    selected: List<ActorUi>,
    onApply: (List<ActorUi>) -> Unit,
    onDismiss: () -> Unit,
    title: String = "Assignees",
    multiSelect: Boolean = true,
) {
    var query by remember { mutableStateOf("") }
    val found = rememberSearch(query) { text ->
        if (text.isEmpty()) emptyList() else query(
            FindPeopleQuery(text),
        ).search.nodes.orEmpty().mapNotNull { it?.onUser?.actorFields?.toUi() }
    }
    val initial = remember { selected }
    SelectPanel(
        title = title,
        items = if (query.isBlank()) initial else found.items.map { person -> initial.firstOrNull { it.id == person.id } ?: person },
        selected = initial.toSet(),
        onApply = { onApply(it.toList()) },
        onDismiss = onDismiss,
        searchText = { it.login },
        multiSelect = multiSelect,
        loading = query.isNotBlank() && found.loading,
        placeholder = "Search people",
        emptyText = found.error ?: if (query.isBlank()) "Type a name to find people" else "Nobody matches",
        onSearch = { query = it },
    ) { person ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(person.avatarUrl, null, size = 24.dp)
            Text(person.login)
            person.name?.let { Text(it, color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}
