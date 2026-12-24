package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

private class Tool(val icon: ImageVector, val description: String, val change: EditorText.() -> EditorText)

/** The buttons of github.com's editor in the same order. They scroll sideways on narrow screens. */
@Composable
internal fun EditorToolbar(hasRepo: Boolean, suggestedLines: String?, onEdit: (EditorText.() -> EditorText) -> Unit) {
    var isShowingReplies by remember { mutableStateOf(false) }
    var isExplainingImages by remember { mutableStateOf(false) }
    val tools = remember(hasRepo, suggestedLines) { tools(hasRepo, suggestedLines) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        tools.forEach { tool -> IconButton(tool.icon, tool.description, { onEdit(tool.change) }, iconSize = ICON_SIZE) }
        IconButton(Octicons.Image16, "Add images", { isExplainingImages = true }, iconSize = ICON_SIZE)
        IconButton(Octicons.Reply16, "Saved replies", { isShowingReplies = true }, iconSize = ICON_SIZE)
    }
    if (isShowingReplies) {
        SavedReplies(onDismiss = { isShowingReplies = false }) { reply ->
            isShowingReplies = false
            onEdit { insertText(reply) }
        }
    }
    if (isExplainingImages) {
        ImageExplanation(onDismiss = { isExplainingImages = false }) {
            isExplainingImages = false
            onEdit { insertImage() }
        }
    }
}

private fun tools(hasRepo: Boolean, suggestedLines: String?): List<Tool> = listOfNotNull(
    suggestedLines?.let { lines -> Tool(Octicons.FileDiff16, "Add a suggestion") { insertSuggestion(lines) } },
    Tool(Octicons.Heading16, "Heading") { toggleLines(LinePrefix.Heading) },
    Tool(Octicons.Bold16, "Bold") { toggleAround("**") },
    Tool(Octicons.Italic16, "Italic") { toggleAround("_") },
    Tool(Octicons.Quote16, "Quote") { toggleLines(LinePrefix.Quote) },
    Tool(Octicons.Code16, "Code") { toggleCode() },
    Tool(Octicons.Link16, "Link") { insertLink() },
    Tool(Octicons.ListOrdered16, "Numbered list") { toggleLines(LinePrefix.Numbers) },
    Tool(Octicons.ListUnordered16, "Unordered list") { toggleLines(LinePrefix.Bullets) },
    Tool(Octicons.Tasklist16, "Task list") { toggleLines(LinePrefix.Tasks) },
    Tool(Octicons.Mention16, "Mention") { insertTrigger('@') },
    if (hasRepo) Tool(Octicons.CrossReference16, "Reference") { insertTrigger('#') } else null,
)

@Composable
private fun ImageExplanation(onDismiss: () -> Unit, onInsertLink: () -> Unit) {
    PrimerDialog(
        title = "Add images",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button("Insert image link", onInsertLink, variant = ButtonVariant.Primary)
        },
    ) {
        Text("GitHub only accepts uploads to comments on its website, not from apps.")
        Text("You can show an image that is already online by inserting its address here.")
    }
}

private val ICON_SIZE = 18.dp
