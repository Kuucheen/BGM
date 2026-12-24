package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun EditGistScreen(name: String?, model: EditGistModel = koinViewModel { parametersOf(name) }) {
    val navigator = LocalNavigator.current
    val source by model.source.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(if (name == null) "New gist" else "Edit gist", onBack = navigator::back)
        when (val state = source) {
            LoadState.Loading -> SkeletonList()
            is LoadState.Failed -> ErrorState(state.error, model.source::refresh)
            is LoadState.Loaded -> GistEditor(model, isNew = name == null) { saved ->
                if (name == null) navigator.replace(Route.Gist(saved)) else navigator.back()
            }
        }
    }
}

@Composable
private fun GistEditor(model: EditGistModel, isNew: Boolean, onSaved: (name: String) -> Unit) {
    val draft by model.draft.collectAsStateWithLifecycle()
    val restored by model.restored.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    // Complaining about empty fields before anybody had the chance to fill them would be rude.
    var showProblems by rememberSaveable { mutableStateOf(false) }
    val saving = EditGistModel.SAVE in running

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            if (restored) {
                Banner("These are your changes from last time. They aren't on GitHub yet.") { LinkText("Discard changes", model::discard) }
            }
            FormField("Gist description") {
                TextInput(draft.description, { text -> model.edit { it.copy(description = text) } }, placeholder = "What is it about?", enabled = !saving)
            }
            draft.files.forEach { file ->
                key(file.key) {
                    FileEditor(
                        file = file,
                        problem = draft.problemWith(file).takeIf { showProblems },
                        enabled = !saving,
                        onChange = { changed -> model.edit { it.with(changed) } },
                        onRemove = if (draft.files.size > 1) ({ model.edit { it.without(file) } }) else null,
                    )
                }
            }
            Button("Add file", { model.edit { it.withNewFile() } }, leadingIcon = Octicons.Plus16, enabled = !saving)
            if (isNew) VisibilityChoice(draft.isPublic) { isPublic -> model.edit { it.copy(isPublic = isPublic) } }
        }
        Divider()
        Button(
            text = if (!isNew) "Update ${if (draft.isPublic) "public" else "secret"} gist" else if (draft.isPublic) "Create public gist" else "Create secret gist",
            onClick = {
                showProblems = true
                if (draft.isValid) model.save(onSaved)
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            variant = ButtonVariant.Primary,
            enabled = draft.isChanged,
            loading = saving,
        )
    }
}

@Composable
private fun FileEditor(file: DraftFile, problem: String?, enabled: Boolean, onChange: (DraftFile) -> Unit, onRemove: (() -> Unit)?) {
    FormField(label = "File", error = problem) {
        BorderBox {
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (onRemove == null) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextInput(
                    value = file.name,
                    onValueChange = { onChange(file.copy(name = it)) },
                    modifier = Modifier.weight(1f),
                    placeholder = "Filename including extension…",
                    monospace = true,
                    enabled = enabled,
                )
                if (onRemove != null) {
                    IconButton(Octicons.Trash16, "Remove file", onRemove, tint = PrimerTheme.colors.foreground.danger, iconSize = 16.dp, enabled = enabled)
                }
            }
            Divider()
            val padding = Modifier.padding(8.dp)
            when {
                !file.isText -> Text(
                    "This file can't be edited here, only renamed or removed.",
                    Modifier.padding(16.dp),
                    color = PrimerTheme.colors.foreground.muted,
                )
                file.name.endsWith(".md", ignoreCase = true) ->
                    MarkdownEditor(file.content, { onChange(file.copy(content = it)) }, padding, placeholder = "", minLines = 10, enabled = enabled)
                else -> TextInput(file.content, { onChange(file.copy(content = it)) }, padding, minLines = 10, monospace = true, enabled = enabled)
            }
        }
    }
}

@Composable
private fun VisibilityChoice(isPublic: Boolean, onChange: (Boolean) -> Unit) {
    FormField("Visibility", hint = "A secret gist can be made public later on github.com, but not the other way round.") {
        BorderBox {
            VisibilityOption("Secret", "Hidden from search engines, but visible to anyone you give the URL to.", !isPublic) { onChange(false) }
            Divider()
            VisibilityOption("Public", "Visible to everyone.", isPublic) { onChange(true) }
        }
    }
}

@Composable
private fun VisibilityOption(title: String, description: String, selected: Boolean, onSelect: () -> Unit) {
    ActionListItem(
        onClick = onSelect,
        leading = { RadioButton(selected, null) },
    ) {
        Text(title)
        Text(description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
    }
}
