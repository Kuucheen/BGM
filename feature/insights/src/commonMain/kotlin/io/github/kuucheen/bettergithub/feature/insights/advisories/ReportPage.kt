package io.github.kuucheen.bettergithub.feature.insights.advisories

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.feature.insights.alerts.Severity
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

internal class ReportModel(private val repo: RepoId, private val isDraft: Boolean, private val github: GitHubClient) : ScreenModel() {
    private val _form = MutableStateFlow(AdvisoryForm())
    val form: StateFlow<AdvisoryForm> = _form.asStateFlow()

    fun edit(change: (AdvisoryForm) -> AdvisoryForm) = _form.update(change)

    fun clear() {
        _form.value = AdvisoryForm()
    }

    fun editProduct(index: Int, change: (ProductForm) -> ProductForm) =
        edit { it.copy(products = it.products.mapIndexed { at, product -> if (at == index) change(product) else product }) }

    /** Calls [onDone] with the id of the new advisory. */
    fun submit(onDone: (ghsaId: String) -> Unit) = action("submit") {
        val path = "/repos/$repo/security-advisories" + if (isDraft) "" else "/reports"
        val created = github.post<Advisory>(path, form.value.toJson(isDraft))
        clear()
        onDone(created.ghsaId)
    }
}

/** Enough to see the whole outline that people fill in. */
private const val OUTLINE_LINES = 18

/** The form for reporting a vulnerability in private. Maintainers use it to write an advisory of their own. */
@Composable
internal fun ReportPage(
    repo: RepoId,
    isDraft: Boolean,
    onBack: () -> Unit,
    model: ReportModel = koinViewModel(key = "report:$repo:$isDraft") { parametersOf(repo, isDraft) },
) {
    val navigator = LocalNavigator.current
    val form by model.form.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var asksToDiscard by rememberSaveable { mutableStateOf(false) }
    val close = { if (form.hasChanges) asksToDiscard = true else onBack() }
    ShowMessages(model)
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = form.hasChanges, onBackCompleted = { asksToDiscard = true },
    )
    Column(Modifier.fillMaxSize()) {
        TopBar(
            if (isDraft) "New draft advisory" else "Report a vulnerability",
            subtitle = "$repo",
            onBack = close,
            navigationIcon = Octicons.X24,
        ) {
            Button(
                if (isDraft) "Create" else "Submit",
                {
                    model.submit { id ->
                        onBack()
                        navigator.navigate(Route.Advisory(repo, id))
                    }
                },
                Modifier.padding(end = 12.dp),
                variant = ButtonVariant.Primary, enabled = form.isComplete, loading = "submit" in running,
            )
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(20.dp),
        ) {
            Text(
                if (isDraft) "Only people who maintain $repo can see the draft until you publish it."
                else "Only the maintainers of $repo can see your report. They may invite you to work on a fix together.",
                color = PrimerTheme.colors.foreground.muted,
            )
            FormField("Title", required = true) { TextInput(form.summary, { text -> model.edit { it.copy(summary = text) } }) }
            FormField("Description", required = true) {
                MarkdownEditor(
                    form.description, { text -> model.edit { it.copy(description = text) } }, repo = repo, minLines = OUTLINE_LINES,
                )
            }
            form.products.forEachIndexed { index, product ->
                ProductFields(index, product, canRemove = form.products.size > 1, { model.editProduct(index, it) }) {
                    model.edit { it.copy(products = it.products.filterIndexed { at, _ -> at != index }) }
                }
            }
            Button("Add another product", { model.edit { it.copy(products = it.products + ProductForm()) } }, leadingIcon = Octicons.Plus16)
            FormField("Severity", hint = if (form.cvssVector.isNotBlank()) "Calculated from the CVSS vector" else null) {
                Dropdown(
                    Severity.entries.map { it to it.title }, form.severity, "Select severity",
                ) { severity -> model.edit { it.copy(severity = severity) } }
            }
            FormField("CVSS vector", hint = "Optional, for example CVSS:3.1/AV:N/AC:L/PR:N/UI:N/S:U/C:H/I:H/A:H") {
                TextInput(form.cvssVector, { text -> model.edit { it.copy(cvssVector = text) } }, monospace = true)
            }
        }
    }
    if (asksToDiscard) {
        ConfirmDialog(
            title = "Discard what you wrote?",
            text = "It has not been sent to anybody.",
            confirmText = "Discard",
            onConfirm = {
                model.clear()
                onBack()
            },
            onDismiss = { asksToDiscard = false },
            danger = true,
        )
    }
}

@Composable
private fun ProductFields(
    index: Int,
    product: ProductForm,
    canRemove: Boolean,
    onChange: ((ProductForm) -> ProductForm) -> Unit,
    onRemove: () -> Unit,
) {
    BorderBox(
        header = {
            Text(if (index == 0) "Affected product" else "Affected product ${index + 1}", Modifier.weight(1f))
            if (canRemove) IconButton(Octicons.Trash16, "Remove product", onRemove, iconSize = 16.dp)
        },
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Ecosystem") {
                Dropdown(ADVISORY_ECOSYSTEMS, product.ecosystem, "Select ecosystem") { value -> onChange { it.copy(ecosystem = value) } }
            }
            ProductField("Package name", product.name, "e.g. example.js") { text -> onChange { it.copy(name = text) } }
            ProductField("Affected versions", product.affected, "e.g. < 1.2.3") { text -> onChange { it.copy(affected = text) } }
            ProductField("Patched versions", product.patched, "e.g. 1.2.3") { text -> onChange { it.copy(patched = text) } }
        }
    }
}

@Composable
private fun ProductField(label: String, value: String, example: String, onChange: (String) -> Unit) {
    FormField(label) { TextInput(value, onChange, placeholder = example) }
}

@Composable
private fun <T> Dropdown(options: List<Pair<T, String>>, selected: T?, placeholder: String, onSelect: (T) -> Unit) {
    ActionMenu(options.map { (value, title) -> MenuItem(title, selected = value == selected) { onSelect(value) } }) { open ->
        Button(options.firstOrNull { it.first == selected }?.second ?: placeholder, open, trailingIcon = Octicons.TriangleDown16)
    }
}
