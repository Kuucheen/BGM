package io.github.kuucheen.bettergithub.feature.releases.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.releases.RefPanel
import io.github.kuucheen.bettergithub.feature.releases.releases.Asset
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.size
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class OpenPanel { Tag, Target, PreviousTag, Category }

@Composable
fun EditReleaseScreen(repo: RepoId, tag: String?) {
    val model = koinViewModel<EditReleaseModel>(key = "edit-release:$repo@$tag") { parametersOf(repo, tag) }
    val navigator = LocalNavigator.current
    val saved by model.saved.collectAsStateWithLifecycle()
    val options by model.options.state.collectAsStateWithLifecycle()
    ShowMessages(model)
    LaunchedEffect(saved) {
        val savedTag = saved ?: return@LaunchedEffect
        // Releases are edited from their own screen, which is still open and loads the new version.
        if (savedTag == tag) navigator.back() else navigator.replace(Route.Release(repo, savedTag))
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (options.valueOrNull?.existing != null) "Edit release" else "New release", subtitle = "$repo", onBack = navigator::back)
        // Without pull to refresh, which would load the form again and lose what was typed.
        when (val current = options) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { Spinner() }
            is LoadState.Failed -> ErrorState(current.error, model.options::refresh)
            is LoadState.Loaded -> Form(repo, current.value, model)
        }
    }
}

@Composable
private fun Form(repo: RepoId, options: ReleaseFormOptions, model: EditReleaseModel) {
    val form by model.form.collectAsStateWithLifecycle()
    var panel by remember { mutableStateOf<OpenPanel?>(null) }
    val isPublic = options.existing?.isDraft == false
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(20.dp)) {
        TagFields(form, options, isPublic) { panel = it }
        FormField(
            "Release title",
        ) { TextInput(form.title, { text -> model.edit { it.copy(title = text) } }, placeholder = "Release title") }
        Notes(repo, form, model) { panel = OpenPanel.PreviousTag }
        if (options.existing?.isImmutable != true) Attachments(model)
        ReleaseSwitches(form, model)
        if (!isPublic && options.discussionCategories.isNotEmpty()) {
            FormField("Discussion", hint = "People can comment on the release and react to it there.") {
                Button(
                    form.discussionCategory ?: "No discussion", { panel = OpenPanel.Category },
                    leadingIcon = Octicons.CommentDiscussion16, trailingIcon = Octicons.TriangleDown16,
                )
            }
        }
        SaveButtons(isPublic, form, model)
    }
    Panels(panel, form, options, model) { panel = null }
}

@Composable
private fun TagFields(form: ReleaseForm, options: ReleaseFormOptions, isPublic: Boolean, onOpen: (OpenPanel) -> Unit) {
    FormField(
        "Tag",
        required = true,
        hint = when {
            isPublic -> null
            form.target != null -> "This tag will be created from the target when you publish this release."
            else -> "Choose an existing tag, or create a new tag when you publish this release."
        },
    ) {
        Button(
            form.tag.ifEmpty { "Select tag" }, { onOpen(OpenPanel.Tag) },
            leadingIcon = Octicons.Tag16, trailingIcon = Octicons.TriangleDown16, enabled = !isPublic,
        )
    }
    if (form.target != null) {
        FormField("Target") {
            Button(form.target, { onOpen(OpenPanel.Target) }, leadingIcon = Octicons.GitBranch16, trailingIcon = Octicons.TriangleDown16)
        }
    }
}

@Composable
private fun Notes(repo: RepoId, form: ReleaseForm, model: EditReleaseModel, onChoosePrevious: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    FormField("Release notes") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    "Generate release notes", { model.generateNotes(previousTag = null) }, size = ButtonSize.Small,
                    enabled = form.tag.isNotEmpty(), loading = EditReleaseModel.GENERATE in running,
                )
                Button(
                    "Since…",
                    onChoosePrevious,
                    size = ButtonSize.Small,
                    trailingIcon = Octicons.TriangleDown16,
                    enabled = form.tag.isNotEmpty(),
                )
            }
            MarkdownEditor(
                form.notes,
                { text -> model.edit { it.copy(notes = text) } },
                placeholder = "Describe this release",
                repo = repo,
                minLines = 10,
            )
        }
    }
}

@Composable
private fun Attachments(model: EditReleaseModel) {
    val attachments by model.attachments.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<Asset?>(null) }
    val picker = rememberFilePickerLauncher(mode = FileKitMode.Multiple()) { files -> files?.let(model::attach) }
    FormField("Attached files", hint = "Each file may be up to ${formatBytes(EditReleaseModel.LARGEST_FILE)} in size.") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (attachments.uploaded.isNotEmpty() || attachments.waiting.isNotEmpty()) {
                BorderBox {
                    attachments.uploaded.forEachIndexed { index, asset ->
                        if (index > 0) Divider()
                        AttachmentRow(asset.name, formatBytes(asset.size)) { deleting = asset }
                    }
                    attachments.waiting.forEachIndexed { index, file ->
                        if (index > 0 || attachments.uploaded.isNotEmpty()) Divider()
                        AttachmentRow(file.name, "${formatBytes(file.size())} · uploads when you save") { model.detach(file) }
                    }
                }
            }
            Button("Attach files", { picker.launch() }, leadingIcon = Octicons.Upload16)
        }
    }
    deleting?.let { asset ->
        ConfirmDialog(
            title = "Delete ${asset.name}?",
            text = "The file is removed from the release right away, even if you don't save your other changes.",
            confirmText = "Delete file",
            onConfirm = { model.deleteAsset(asset) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun AttachmentRow(name: String, detail: String, onRemove: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        leading = { Octicon(Octicons.Package16, null, tint = muted) },
        trailing = { IconButton(Octicons.X16, "Remove $name", onRemove, iconSize = 16.dp) },
    ) {
        Text(name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        Text(detail, style = PrimerTheme.typography.caption, color = muted)
    }
}

@Composable
private fun ReleaseSwitches(form: ReleaseForm, model: EditReleaseModel) {
    BorderBox {
        CheckboxRow(
            "Set as a pre-release",
            form.isPrerelease,
            { checked -> model.edit { it.copy(isPrerelease = checked) } },
            description = "This release will be labeled as non-production ready.",
        )
        Divider()
        CheckboxRow(
            "Set as the latest release",
            form.isLatest == true && !form.isPrerelease,
            { checked -> model.edit { it.copy(isLatest = checked) } },
            description = "This release will be labeled as the latest for this repository.",
            enabled = !form.isPrerelease,
        )
    }
}

@Composable
private fun SaveButtons(isPublic: Boolean, form: ReleaseForm, model: EditReleaseModel) {
    val running by model.running.collectAsStateWithLifecycle()
    val isSaving = EditReleaseModel.SAVE in running || EditReleaseModel.SAVE_DRAFT in running
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            if (isPublic) "Update release" else "Publish release",
            { model.save(asDraft = false) },
            Modifier.fillMaxWidth(),
            variant = ButtonVariant.Primary,
            enabled = form.tag.isNotEmpty() && !isSaving,
            loading = EditReleaseModel.SAVE in running,
        )
        if (!isPublic) {
            Button(
                "Save draft",
                { model.save(asDraft = true) },
                Modifier.fillMaxWidth(),
                enabled = form.tag.isNotEmpty() && !isSaving,
                loading = EditReleaseModel.SAVE_DRAFT in running,
            )
        }
    }
}

@Composable
private fun Panels(panel: OpenPanel?, form: ReleaseForm, options: ReleaseFormOptions, model: EditReleaseModel, onDismiss: () -> Unit) {
    when (panel) {
        OpenPanel.Tag -> RefPanel(
            title = "Choose a tag",
            search = model.tags,
            selected = form.tag.ifEmpty { null },
            onSelect = { tag ->
                val exists = tag in model.tags.names.value.orEmpty()
                model.edit { it.copy(tag = tag, target = if (exists) null else it.target ?: options.defaultBranch) }
            },
            onDismiss = onDismiss,
            newText = { "Create new tag: $it on publish" },
        )
        OpenPanel.Target -> RefPanel(
            "Target", model.branches, form.target, { branch -> model.edit { it.copy(target = branch) } }, onDismiss,
        )
        OpenPanel.PreviousTag -> RefPanel("Generate notes since", model.tags, selected = null, model::generateNotes, onDismiss)
        OpenPanel.Category -> SelectPanel(
            title = "Discussion category",
            items = listOf(null) + options.discussionCategories,
            selected = setOf(form.discussionCategory),
            onApply = { choice -> model.edit { it.copy(discussionCategory = choice.first()) } },
            onDismiss = onDismiss,
            searchText = { it.orEmpty() },
            multiSelect = false,
        ) { Text(it ?: "No discussion") }
        null -> Unit
    }
}
