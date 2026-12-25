package io.github.kuucheen.bettergithub.feature.projects.view

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.feature.projects.filter.completeFilter
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectModel
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectScreenState
import kotlinx.coroutines.delay

private const val TYPING_PAUSE_MILLIS = 250L

/** The filter of a view with completions below while typing, its slices, and buttons to save or discard changes. */
@Composable
internal fun ViewToolbar(screen: ProjectScreenState, model: ProjectModel, onOptions: () -> Unit) {
    val view = screen.view
    var filter by remember(view.id) { mutableStateOf(TextFieldValue(view.filter)) }
    var isFocused by remember { mutableStateOf(false) }
    var applied by remember(view.id) { mutableStateOf(view.filter) }
    // The filter also changes from outside, when changes are discarded. What was typed here comes back a bit later, when there
    // may be more text already.
    LaunchedEffect(view.filter) {
        if (view.filter == applied) return@LaunchedEffect
        applied = view.filter
        filter = TextFieldValue(view.filter, TextRange(view.filter.length))
    }
    LaunchedEffect(filter.text) {
        if (filter.text == applied) return@LaunchedEffect
        delay(TYPING_PAUSE_MILLIS)
        applied = filter.text
        model.changeView(view.copy(filter = filter.text))
    }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            Arrangement.spacedBy(8.dp),
            Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), Alignment.CenterEnd) {
                TextInput(
                    filter,
                    { filter = it },
                    Modifier.fillMaxWidth().onFocusChanged { isFocused = it.hasFocus },
                    placeholder = "Filter by keyword or by field",
                )
                if (filter.text.isNotEmpty()) IconButton(Octicons.X16, "Clear filter", { filter = TextFieldValue("") }, iconSize = 16.dp)
            }
            IconButton(
                Octicons.Sliders16,
                "View options",
                onOptions,
                bordered = true,
                iconSize = 16.dp,
                tint = if (screen.isRearranged) PrimerTheme.colors.foreground.accent else PrimerTheme.colors.foreground.muted,
            )
        }
        if (isFocused) {
            val completions = remember(filter.text, screen.project, screen.items.items) {
                completeFilter(filter.text, screen.project.fields, screen.items.items)
            }
            if (completions.isNotEmpty()) Chips {
                completions.forEach { completion ->
                    FilterChip(
                        completion.text,
                        false,
                        { filter = TextFieldValue(completion.filter, TextRange(completion.filter.length)) },
                        dropdown = false,
                    )
                }
            }
        }
        if (screen.content.unknownNames.isNotEmpty()) {
            Text(
                "There is no field named ${screen.content.unknownNames.joinToString(" or ") { "\"$it\"" }}",
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.danger,
            )
        }
        if (screen.content.sliceField != null) {
            Chips {
                FilterChip("All", screen.slice == null, { model.selectSlice(null) }, dropdown = false)
                screen.content.slices.forEach { slice ->
                    FilterChip(
                        "${slice.title} ${slice.count}", screen.slice == slice.key, { model.selectSlice(slice.key) }, dropdown = false,
                    )
                }
            }
        }
        if (screen.hasUnsavedChanges && !isFocused) UnsavedChanges(screen, model)
    }
}

@Composable
private fun Chips(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
        content,
    )
}

@Composable
private fun UnsavedChanges(screen: ProjectScreenState, model: ProjectModel) {
    val running by model.running.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Text(
            plural(screen.content.count, "item") + " in the changed view",
            Modifier.weight(1f),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
        val saved = screen.savedView
        Button(
            "Discard",
            { model.changeView(screen.view.copy(filter = saved.filter, layout = saved.layout, visibleFields = saved.visibleFields)) },
            size = ButtonSize.Small,
        )
        if (screen.project.canUpdate && screen.view.id.isNotEmpty()) {
            Button(
                "Save",
                { model.saveView(screen.view) },
                variant = ButtonVariant.Primary,
                size = ButtonSize.Small,
                loading = ProjectModel.SAVE_VIEW in running,
            )
        }
    }
}
