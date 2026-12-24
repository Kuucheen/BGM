package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.code.diffFile
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.code.file.FileKind
import io.github.kuucheen.bettergithub.feature.code.file.fileKind
import io.github.kuucheen.bettergithub.feature.code.push.FileEdit
import io.github.kuucheen.bettergithub.feature.code.push.PushSheet
import io.github.kuucheen.bettergithub.feature.code.push.afterPush
import io.github.kuucheen.bettergithub.feature.code.shared.FindBar
import io.github.kuucheen.bettergithub.feature.code.shared.parentPath
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.debounce
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private enum class EditTab(val title: String) { Edit("Edit"), Changes("Changes"), Preview("Preview") }

private val SAVE_PAUSE = 400.milliseconds

@Composable
fun EditFileScreen(route: Route.EditFile, model: EditFileModel = koinViewModel { parametersOf(route) }) {
    val navigator = LocalNavigator.current
    val state by model.draft.state.collectAsStateWithLifecycle()
    var committing by remember { mutableStateOf<FileEdit?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize().imePadding()) {
        val draft = state.valueOrNull
        TopBar(
            title = if (route.isNew) "New file" else "Edit file",
            subtitle = "${route.repo}",
            onBack = navigator::back,
            actions = {
                if (draft != null) {
                    Button(
                        "Commit changes…",
                        { committing = draft.toEdit() },
                        Modifier.padding(end = 8.dp),
                        ButtonVariant.Primary,
                        ButtonSize.Small,
                        enabled = draft.problem() == null,
                    )
                }
            },
        )
        when (val current = state) {
            LoadState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { Spinner() }
            is LoadState.Failed -> ErrorState(current.error, model.draft::refresh)
            is LoadState.Loaded -> Editor(current.value, model)
        }
    }
    committing?.let { edit ->
        val draft = state.valueOrNull
        PushSheet(
            route.repo,
            draft?.branch,
            draft?.file?.commit,
            listOf(edit),
            onDismiss = { committing = null },
            onPushed = { result ->
                model.forgetDraft()
                navigator.afterPush(route.repo, result) { branch ->
                    // The file is usually open one screen further back, and loads its new version on its own.
                    if (edit.path == edit.previousPath) navigator.back() else navigator.replace(Route.File(route.repo, branch, edit.path))
                }
            },
        )
    }
}

@Composable
private fun Editor(draft: FileDraft, model: EditFileModel) {
    var tab by rememberSaveable { mutableStateOf(EditTab.Edit) }
    var finding by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var currentMatch by remember { mutableIntStateOf(0) }
    val wrap by koinInject<AppSettings>().codeWrapLines.flow.collectAsStateWithLifecycle()
    val matches = remember(draft.text.text, query) { findRanges(draft.currentText, query) }
    KeepDraft(draft, model)
    Column {
        EditorHeader(draft, tab, onTab = { selected ->
            if (selected == EditTab.Preview) model.preview.refresh()
            tab = selected
        }, onFind = {
            tab = EditTab.Edit
            finding = true
        })
        if (draft.wasRestored) RestoredNote(draft)
        when (tab) {
            EditTab.Edit -> {
                if (finding) {
                    FindBar(query, {
                        query = it
                        currentMatch = 0
                    }, matches.size, currentMatch, { currentMatch = it }, onClose = {
                        finding = false
                        query = ""
                    })
                }
                CodeEditor(draft.text, draft.name, wrap, Modifier.weight(1f), matches, currentMatch)
                SymbolKeys(draft, Modifier.navigationBarsPadding())
            }
            EditTab.Changes -> Changes(draft)
            EditTab.Preview -> MarkdownPreview(draft, model)
        }
    }
}

/** Saves the text and a step for undoing whenever the user pauses, and again when the screen goes away. */
@Composable
private fun KeepDraft(draft: FileDraft, model: EditFileModel) {
    LaunchedEffect(draft) {
        snapshotFlow { draft.text.text }.debounce(SAVE_PAUSE).collect {
            draft.record()
            model.save(draft)
        }
    }
    DisposableEffect(draft) { onDispose { model.save(draft) } }
}

@Composable
private fun RestoredNote(draft: FileDraft) {
    val text = if (draft.isOutdated) {
        "Your changes from last time are back, but the file has changed since then. Look at the changes before you commit them."
    } else {
        "Your changes from last time are back."
    }
    val variant = if (draft.isOutdated) BannerVariant.Warning else BannerVariant.Info
    Banner(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), variant, action = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button("Keep", { draft.wasRestored = false }, size = ButtonSize.Small)
            Button("Discard", draft::discardRestored, size = ButtonSize.Small, variant = ButtonVariant.Danger)
        }
    })
}

@Composable
private fun EditorHeader(draft: FileDraft, tab: EditTab, onTab: (EditTab) -> Unit, onFind: () -> Unit) {
    val tabs = if (fileKind(draft.name) == FileKind.Markup) EditTab.entries else listOf(EditTab.Edit, EditTab.Changes)
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
        TextInput(draft.path, { draft.path = it }, placeholder = "Name your file…", leadingIcon = Octicons.File16, monospace = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SegmentedControl(tabs.map { it.title }, tabs.indexOf(tab).coerceAtLeast(0), { onTab(tabs[it]) })
            Spacer(Modifier.weight(1f))
            draft.branch?.let { BranchName(it, Modifier.widthIn(max = 120.dp)) }
            IconButton(Octicons.Search16, "Find in file", onFind, iconSize = 16.dp)
        }
    }
    Divider()
}

@Composable
private fun Changes(draft: FileDraft) {
    val file = remember(draft.text.text, draft.path) {
        val patch = unifiedPatch(draft.originalText, draft.currentText)
        DiffFile(
            path = draft.path,
            previousPath = draft.originalPath.takeIf { !draft.isNew && it != draft.path },
            change = when {
                draft.isNew -> FileChange.Added
                draft.path != draft.originalPath -> FileChange.Renamed
                else -> FileChange.Modified
            },
            additions = patch?.lineSequence()?.count { it.startsWith("+") } ?: 0,
            deletions = patch?.lineSequence()?.count { it.startsWith("-") } ?: 0,
            patch = patch.orEmpty(),
        )
    }
    if (draft.problem() != null && file.patch.isNullOrEmpty()) {
        Blankslate("There are no changes yet", icon = Octicons.Diff24)
    } else {
        LazyColumn(Modifier.fillMaxSize()) { diffFile(file) }
    }
}

@Composable
private fun MarkdownPreview(draft: FileDraft, model: EditFileModel) {
    LoadContent(model.preview, placeholder = { Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { Spinner() } }) { html ->
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            GitHubHtml(
                html,
                Modifier.fillMaxWidth().padding(16.dp),
                repo = draft.file?.location?.repo,
                ref = draft.branch,
                path = draft.path.parentPath(),
            )
        }
    }
}

private fun findRanges(text: String, query: String): List<TextRange> {
    if (query.isEmpty()) return emptyList()
    return generateSequence(text.indexOf(query, 0, ignoreCase = true)) { text.indexOf(query, it + query.length, ignoreCase = true) }
        .takeWhile { it >= 0 }
        .map { TextRange(it, it + query.length) }
        .toList()
}
