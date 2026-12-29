package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.navigation.SearchType
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.search.query.SavedSearch
import io.github.kuucheen.bettergithub.feature.search.query.SearchQuery
import io.github.kuucheen.bettergithub.feature.search.query.typeOf
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** One field for everything: suggestions while typing, and the results of all types afterwards. */
@Composable
fun SearchScreen(
    route: Route.Search,
    model: SearchModel = koinViewModel { parametersOf(route) },
    suggestions: SuggestionsModel = koinViewModel(),
) {
    val navigator = LocalNavigator.current
    val focusManager = LocalFocusManager.current
    val active by model.active.collectAsStateWithLifecycle()
    val isSaved by model.isSaved.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(active == null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(cursorAtEnd(route.query)) }
    val focus = remember { FocusRequester() }
    ShowMessages(model)
    val keyboard = LocalSoftwareKeyboardController.current
    val results = key(active?.query) { rememberSaveableStateHolder() }
    LaunchedEffect(editing) { if (editing || active == null) focus.requestFocus() }

    fun edit(text: String) {
        field = cursorAtEnd(text)
        if (editing) {
            focus.requestFocus()
            keyboard?.show()
        }
        editing = true
    }

    fun submit(text: String, type: SearchType? = null) {
        val query = SearchQuery.parse(text)
        if (query.isBlank) return
        field = cursorAtEnd("$query")
        val selected = when {
            type != null -> type
            query.value("repo") == null || query.text.isBlank() -> null
            query.numberedReference() != null -> SearchType.Issues
            else -> typeOf(query) ?: active?.type?.takeIf { it in repositoryTypes } ?: SearchType.Code
        }
        model.search(query, selected)
        editing = false
        focusManager.clearFocus()
    }

    fun stopEditing() {
        editing = false
        focusManager.clearFocus()
    }

    removing?.let { encoded ->
        val search = SavedSearch.parse(encoded)
        ConfirmDialog(
            title = "Remove saved search?",
            text = search.query,
            confirmText = "Remove",
            danger = true,
            onConfirm = { suggestions.removeSaved(search) },
            onDismiss = { removing = null },
        )
    }

    val canStopEditing = editing && active != null
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), isBackEnabled = canStopEditing, onBackCompleted = ::stopEditing)

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(PrimerTheme.colors.component.headerBg).windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Octicons.ArrowLeft24, "Back", { if (canStopEditing) stopEditing() else navigator.back() }, tint = PrimerTheme.colors.foreground.default)
                val search = active
                if (editing || search == null) {
                    SearchField(
                        value = field,
                        onValueChange = { field = it },
                        onSearch = { submit(field.text) },
                        onClear = { edit("") },
                        modifier = Modifier.weight(1f).focusRequester(focus),
                    )
                    Spacer(Modifier.width(12.dp))
                } else {
                    val query = search.query.toString()
                    SearchButton(query, onClick = { edit(query) }, onClear = { edit("") }, modifier = Modifier.weight(1f))
                    IconButton(
                        if (isSaved) Octicons.BookmarkFilled16 else Octicons.Bookmark16,
                        if (isSaved) "Remove from saved searches" else "Save this search",
                        { if (isSaved) removing = search.saved.serialize() else model.save() },
                        tint = if (isSaved) PrimerTheme.colors.foreground.accent else PrimerTheme.colors.foreground.muted,
                        iconSize = 18.dp,
                    )
                }
            }
            if (editing) Divider(color = PrimerTheme.colors.border.default)
        }
        val search = active
        if (editing || search == null) {
            LaunchedEffect(field.text) { suggestions.setText(field.text) }
            SuggestionList(field.text, suggestions, onSearch = ::submit, onFill = ::edit, onRemoveSaved = { removing = it.serialize() })
        } else {
            SearchResults(search, model, results, onEdit = { edit(it.toString()) })
        }
    }
}

private fun cursorAtEnd(text: String) = TextFieldValue(text, TextRange(text.length))
