package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

private val symbols = listOf(
    "{", "}", "(", ")", "[", "]", "<", ">", "\"", "'", "`", "=", ":", ";", "/", "\\",
    "|", "&", "!", "?", "_", "-", "+", "*", "#", "$", "@", "%", "~", "^",
)

/** The row above the keyboard with everything phone keyboards hide. */
@Composable
fun SymbolKeys(draft: FileDraft, modifier: Modifier = Modifier) {
    val indentation = remember(draft) { indentationOf(draft.originalText) }
    Column(modifier.background(PrimerTheme.colors.background.muted)) {
        Divider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(Octicons.Undo16, "Undo", draft::undo, enabled = draft.history.canUndo, iconSize = 16.dp)
            IconButton(Octicons.Redo16, "Redo", draft::redo, enabled = draft.history.canRedo, iconSize = 16.dp)
            Divider(Modifier.width(1.dp).height(24.dp))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                IconButton(Octicons.Tab16, "Tab", { draft.insert(indentation) }, iconSize = 16.dp)
                IconButton(Octicons.ArrowLeft16, "Cursor left", { draft.moveCursor(CursorDirection.Left) }, iconSize = 16.dp)
                IconButton(Octicons.ArrowRight16, "Cursor right", { draft.moveCursor(CursorDirection.Right) }, iconSize = 16.dp)
                IconButton(Octicons.ArrowUp16, "Cursor up", { draft.moveCursor(CursorDirection.Up) }, iconSize = 16.dp)
                IconButton(Octicons.ArrowDown16, "Cursor down", { draft.moveCursor(CursorDirection.Down) }, iconSize = 16.dp)
                symbols.forEach { symbol ->
                    Box(Modifier.size(44.dp).clickable(role = Role.Button) { draft.insert(symbol) }, Alignment.Center) {
                        Text(symbol, style = PrimerTheme.typography.codeBlock)
                    }
                }
            }
        }
    }
}
