package io.github.kuucheen.bettergithub.feature.repo.create

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.repo.PickerButton
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun NewRepoScreen(model: NewRepoModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val created by model.created.collectAsStateWithLifecycle()
    ShowMessages(model)
    LaunchedEffect(created) { created?.let { navigator.replace(Route.Repo(it)) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar("New repository", onBack = navigator::back)
        LoadContent(model.owners) { owners -> NewRepoForm(owners, model) }
    }
}

@Composable
private fun NewRepoForm(owners: List<RepoOwner>, model: NewRepoModel) {
    val form by model.form.collectAsStateWithLifecycle()
    val nameCheck by model.nameCheck.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(20.dp)) {
        Text(
            "A repository contains all project files, including the revision history.",
            color = PrimerTheme.colors.foreground.muted,
        )
        FormField("Owner", required = true) { OwnerPicker(owners, form.owner, { owner -> model.edit { it.copy(owner = owner) } }) }
        RepoNameField(form.name, form.owner?.login, nameCheck) { name -> model.edit { it.copy(name = name) } }
        FormField("Description") {
            TextInput(form.description, { text -> model.edit { it.copy(description = text) } }, placeholder = "Optional", minLines = 2)
        }
        Visibility(form.isPrivate) { isPrivate -> model.edit { it.copy(isPrivate = isPrivate) } }
        StartWith(form, model)
        Button(
            "Create repository",
            model::create,
            Modifier.fillMaxWidth(),
            variant = ButtonVariant.Primary,
            enabled = form.owner != null && form.repositoryName.isNotEmpty() && nameCheck != NameCheck.Taken,
            loading = NewRepoModel.CREATE in running,
        )
    }
}

/** The name of a new repository or fork, with a remark on whether it can be used. */
@Composable
internal fun RepoNameField(name: String, owner: String?, check: NameCheck, onNameChange: (String) -> Unit) {
    val final = repositoryName(name)
    val hint = when {
        final.isEmpty() -> "Great repository names are short and memorable."
        final != name && check != NameCheck.Checking -> "Your new repository will be created as $final."
        check == NameCheck.Checking -> "Checking availability…"
        check == NameCheck.Available -> "$final is available."
        else -> null
    }
    val error = if (check == NameCheck.Taken) "The repository $final already exists on the account ${owner.orEmpty()}." else null
    FormField("Repository name", required = true, hint = hint, error = error) {
        TextInput(name, onNameChange, isError = error != null)
    }
}

@Composable
private fun Visibility(isPrivate: Boolean, onChange: (Boolean) -> Unit) {
    FormField("Visibility") {
        BorderBox {
            VisibilityOption(
                "Public",
                "Anyone on the internet can see this repository. You choose who can commit.",
                isPrivate = false,
                selected = !isPrivate,
            ) { onChange(false) }
            Divider()
            VisibilityOption(
                "Private", "You choose who can see and commit to this repository.", isPrivate = true, selected = isPrivate,
            ) { onChange(true) }
        }
    }
}

@Composable
private fun VisibilityOption(title: String, description: String, isPrivate: Boolean, selected: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = onClick,
        leading = { RadioButton(selected, null) },
        trailing = { Octicon(if (isPrivate) Octicons.Lock24 else Octicons.Repo24, null, tint = muted, size = 24.dp) },
    ) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        Text(description, style = PrimerTheme.typography.bodySmall, color = muted)
    }
}

/** A template, or the files a repository can start with. */
@Composable
private fun StartWith(form: NewRepoForm, model: NewRepoModel) {
    FormField(
        "Start with a template", hint = "Templates pre-configure your repository with files.",
    ) { TemplatePicker(form.template, model) }
    if (form.template != null) {
        CheckboxRow(
            "Include all branches",
            form.includeAllBranches,
            { checked -> model.edit { it.copy(includeAllBranches = checked) } },
            description = "Copy all branches from ${form.template} and not just the default branch.",
        )
        return
    }
    BorderBox {
        SwitchRow(
            "Add README",
            form.addReadme,
            { checked -> model.edit { it.copy(addReadme = checked) } },
            description = "READMEs can be used as longer descriptions.",
        )
        Divider()
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Add .gitignore", hint = ".gitignore tells git which files not to track.") { GitignorePicker(form.gitignore, model) }
            FormField("Add license", hint = "Licenses explain how others can use your code.") { LicensePicker(form.license, model) }
        }
    }
}

@Composable
private fun TemplatePicker(selected: RepoId?, model: NewRepoModel) {
    var open by remember { mutableStateOf(false) }
    PickerButton(selected?.toString() ?: "No template", { open = true }, icon = Octicons.RepoTemplate16)
    if (!open) return
    LaunchedEffect(model) { model.observeTemplates() }
    val found by model.templates.collectAsStateWithLifecycle()
    SelectPanel<Template?>(
        title = "Choose a template",
        items = listOf(null) + found.orEmpty(),
        selected = emptySet(),
        onApply = { choice -> model.edit { it.copy(template = choice.firstOrNull()?.repo) } },
        onDismiss = {
            open = false
            model.searchTemplates("")
        },
        searchText = { "${it?.repo}" },
        multiSelect = false,
        loading = found == null,
        placeholder = "Search templates",
        onSearch = model::searchTemplates,
    ) { template ->
        Text(template?.repo?.toString() ?: "No template", maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        if (!template?.description.isNullOrBlank()) {
            Text(
                template.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GitignorePicker(selected: String?, model: NewRepoModel) {
    var open by remember { mutableStateOf(false) }
    PickerButton(selected ?: "No .gitignore", { open = true })
    if (!open) return
    val templates by model.gitignores.state.collectAsStateWithLifecycle()
    SelectPanel(
        title = "Choose a .gitignore template",
        items = listOf(null) + templates.valueOrNull.orEmpty(),
        selected = setOf(selected),
        onApply = { choice -> model.edit { it.copy(gitignore = choice.firstOrNull()) } },
        onDismiss = { open = false },
        searchText = { it.orEmpty() },
        multiSelect = false,
        loading = templates.valueOrNull == null,
    ) { Text(it ?: "No .gitignore") }
}

@Composable
private fun LicensePicker(selected: License?, model: NewRepoModel) {
    var open by remember { mutableStateOf(false) }
    PickerButton(selected?.name ?: "No license", { open = true }, icon = Octicons.Law16)
    if (!open) return
    val licenses by model.licenses.state.collectAsStateWithLifecycle()
    SelectPanel(
        title = "Choose a license",
        items = listOf(null) + licenses.valueOrNull.orEmpty(),
        selected = setOf(selected),
        onApply = { choice -> model.edit { it.copy(license = choice.firstOrNull()) } },
        onDismiss = { open = false },
        searchText = { it?.name.orEmpty() },
        multiSelect = false,
        loading = licenses.valueOrNull == null,
    ) { Text(it?.name ?: "No license") }
}
