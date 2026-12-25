package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/** One entry of an [ActionMenu]. */
class MenuItem(
    val text: String,
    val icon: ImageVector? = null,
    val description: String? = null,
    val danger: Boolean = false,
    val selected: Boolean = false,
    val enabled: Boolean = true,
    /** Draws a line above this entry. */
    val startsGroup: Boolean = false,
    val onClick: () -> Unit,
)

/** A dropdown that opens next to its [anchor]. The anchor receives the function that opens the menu. */
@Composable
fun ActionMenu(items: List<MenuItem>, modifier: Modifier = Modifier, anchor: @Composable (open: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = PrimerTheme.colors
    Box(modifier) {
        anchor { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(12.dp),
            containerColor = colors.component.overlayBg,
            border = BorderStroke(1.dp, colors.border.default),
            tonalElevation = 0.dp,
        ) {
            items.forEach { item ->
                if (item.startsGroup) Divider(Modifier.padding(vertical = 6.dp))
                ActionListItem(
                    text = item.text,
                    description = item.description,
                    icon = item.icon,
                    danger = item.danger,
                    selected = item.selected,
                    enabled = item.enabled,
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                    modifier = Modifier.widthIn(min = 200.dp, max = 320.dp),
                )
            }
        }
    }
}

/** A sheet that slides up from the bottom, for pickers and forms. */
@Composable
fun BottomSheet(onDismiss: () -> Unit, title: String? = null, scrollable: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val colors = PrimerTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
        containerColor = colors.component.overlayBg,
        contentColor = colors.foreground.default,
        tonalElevation = 0.dp,
        scrimColor = colors.component.overlayBackdrop,
        dragHandle = {
            Box(Modifier.padding(vertical = 10.dp).size(width = 36.dp, height = 4.dp).background(colors.border.default, CircleShape))
        },
    ) {
        Box(Modifier.imePadding().navigationBarsPadding()) {
            Column {
                if (title != null) {
                    Text(
                        title,
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).semantics { heading() },
                        style = PrimerTheme.typography.titleMedium,
                    )
                    Divider()
                }
                Column(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier, content = content)
            }
            // The sheet is a window of its own and covers the messages of the screen.
            ToastHost(LocalToaster.current, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** A dialog with free content and a row of buttons. */
@Composable
fun PrimerDialog(title: String, onDismiss: () -> Unit, buttons: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = PrimerTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().imePadding().clip(shape).background(colors.component.overlayBg).border(1.dp, colors.border.default, shape),
        ) {
            Text(title, style = PrimerTheme.typography.titleSmall, modifier = Modifier.padding(16.dp).semantics { heading() })
            Divider()
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
            // Long texts and large fonts need more than one line.
            FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(8.dp, Alignment.End)) { buttons() }
        }
    }
}

/**
 * Asks before doing something. For destructive actions set [danger], and pass [confirmationPhrase] when the user
 * should type a name first, as github.com requires for deleting a repository.
 */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
    confirmationPhrase: String? = null,
) {
    var typed by remember { mutableStateOf("") }
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                confirmText,
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                variant = if (danger) ButtonVariant.Danger else ButtonVariant.Primary,
                enabled = confirmationPhrase == null || typed == confirmationPhrase,
            )
        },
    ) {
        Text(text)
        if (confirmationPhrase != null) {
            FormField("To confirm, type \"$confirmationPhrase\" below") { TextInput(typed, { typed = it }) }
        }
    }
}

/**
 * Primer's `SelectPanel`: a searchable sheet for picking one or several values, such as labels or assignees.
 *
 * With [multiSelect], [onApply] is called once when the sheet closes and the selection changed. Otherwise it is
 * called as soon as an entry is tapped. Set [onSearch] to filter on the server instead of within [items].
 */
@Composable
fun <T> SelectPanel(
    title: String,
    items: List<T>,
    selected: Set<T>,
    onApply: (Set<T>) -> Unit,
    onDismiss: () -> Unit,
    searchText: (T) -> String,
    modifier: Modifier = Modifier,
    multiSelect: Boolean = true,
    loading: Boolean = false,
    placeholder: String = "Filter",
    emptyText: String = "Nothing matches",
    onSearch: ((String) -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(selected) }
    val close = {
        if (multiSelect && chosen != selected) onApply(chosen)
        onDismiss()
    }
    // Selected entries come first, in the order they had when the panel opened.
    val sorted = remember(items, selected) { items.sortedByDescending { it in selected } }
    val visible = if (onSearch != null || query.isBlank()) sorted else sorted.filter { searchText(it).contains(query.trim(), ignoreCase = true) }
    BottomSheet(onDismiss = close, title = title, scrollable = false) {
        SearchInput(
            query,
            {
                query = it
                onSearch?.invoke(it)
            },
            Modifier.padding(16.dp),
            placeholder,
        )
        Divider()
        // With a weight the footer keeps its place when the keyboard leaves little room.
        LazyColumn(modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 480.dp)) {
            if (loading) {
                item { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { Spinner(size = 24.dp) } }
            } else if (visible.isEmpty()) {
                item { Text(emptyText, Modifier.fillMaxWidth().padding(24.dp), color = PrimerTheme.colors.foreground.muted) }
            }
            items(visible) { item ->
                val isChosen = item in chosen
                ActionListItem(
                    onClick = {
                        if (multiSelect) {
                            chosen = if (isChosen) chosen - item else chosen + item
                        } else {
                            onApply(setOf(item))
                            onDismiss()
                        }
                    },
                    leading = { if (multiSelect) Checkbox(isChosen, null) else RadioButton(isChosen, null) },
                ) { itemContent(item) }
            }
        }
        footer?.invoke()
    }
}
