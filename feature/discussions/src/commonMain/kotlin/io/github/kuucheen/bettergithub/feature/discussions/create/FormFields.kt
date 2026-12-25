package io.github.kuucheen.bettergithub.feature.discussions.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.designsystem.style
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** The questions of a discussion form. [rendered] has the HTML for the explanations as soon as GitHub has sent it. */
@Composable
internal fun FormFields(form: DiscussionForm, draft: DiscussionDraft, repo: RepoId, rendered: Map<String, String>) {
    val firstError = form.fields.firstOrNull { draft.errorFor(it) != null }
    val errorPosition = remember { BringIntoViewRequester() }
    LaunchedEffect(draft.attempts) { if (firstError != null) errorPosition.bringIntoView() }
    form.elements.forEach { element ->
        when (element) {
            is FormElement.Markdown -> Explanation(element.text, repo, rendered)
            is FormElement.Field -> FormField(
                label = element.label,
                modifier = if (element == firstError) Modifier.bringIntoViewRequester(errorPosition) else Modifier,
                required = element.required,
                error = draft.errorFor(element),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (element.description.isNotEmpty()) Explanation(element.description, repo, rendered)
                    FieldInput(element, draft.answer(element), repo, rendered) { draft.changeAnswer(element, it) }
                }
            }
        }
    }
}

@Composable
private fun Explanation(text: String, repo: RepoId, rendered: Map<String, String>, modifier: Modifier = Modifier) {
    val html = rendered[text]
    if (html == null) {
        Text(text.trim(), modifier, style = PrimerTheme.typography.bodySmall)
    } else {
        GitHubHtml(html, modifier, repo, compact = true)
    }
}

@Composable
private fun FieldInput(
    field: FormElement.Field,
    value: FormValue,
    repo: RepoId,
    rendered: Map<String, String>,
    onChange: (FormValue) -> Unit,
) {
    val text = (value as? FormValue.Text)?.text.orEmpty()
    val chosen = (value as? FormValue.Choice)?.indices.orEmpty()
    val changeText = { it: String -> onChange(FormValue.Text(it)) }
    when (val input = field.input) {
        is FormInput.Line -> TextInput(text, changeText, placeholder = input.placeholder)
        is FormInput.Area ->
            if (input.render == null) {
                MarkdownEditor(text, changeText, placeholder = input.placeholder, repo = repo, minLines = 5)
            } else {
                TextInput(text, changeText, placeholder = input.placeholder, minLines = 5, monospace = true)
            }
        is FormInput.Dropdown -> Dropdown(field, input, chosen) { onChange(FormValue.Choice(it)) }
        is FormInput.Checkboxes -> input.options.forEachIndexed { index, option ->
            CheckboxOption(option, index in chosen, repo, rendered) { checked ->
                onChange(FormValue.Choice(if (checked) chosen + index else chosen - index))
            }
        }
        FormInput.Upload -> {
            Text(
                "Files can only be uploaded on github.com. Paste links to them here.",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
            TextInput(text, changeText, placeholder = "https://…", minLines = 2)
        }
    }
}

@Composable
private fun Dropdown(field: FormElement.Field, input: FormInput.Dropdown, chosen: Set<Int>, onChange: (Set<Int>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val text = chosen.sorted().mapNotNull(input.options::getOrNull).joinToString(", ")
    Button(text.ifEmpty { if (input.multiple) "Selections" else "Selection" }, { open = true }, trailingIcon = Octicons.TriangleDown16)
    if (open) {
        SelectPanel(
            title = field.label,
            items = input.options.indices.toList(),
            selected = chosen,
            // Tapping the only chosen option again removes it.
            onApply = { onChange(if (!input.multiple && it == chosen) emptySet() else it) },
            onDismiss = { open = false },
            searchText = { input.options[it] },
            multiSelect = input.multiple,
        ) { Text(input.options[it]) }
    }
}

@Composable
private fun CheckboxOption(
    option: FormCheckbox,
    checked: Boolean,
    repo: RepoId,
    rendered: Map<String, String>,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 44.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Checkbox(checked, null)
        Explanation(option.label, repo, rendered, Modifier.weight(1f, fill = false))
        if (option.required) Text("*", color = PrimerTheme.colors.foreground.danger, fontWeight = FontWeight.SemiBold)
    }
}
