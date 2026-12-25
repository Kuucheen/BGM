package io.github.kuucheen.bettergithub.feature.issues.labels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.parseHexColor

/** The form for a new label, or for changing [label]. */
@Composable
internal fun LabelEditor(label: RepoLabel?, model: LabelsModel, onSave: (LabelInput) -> Unit, onDismiss: () -> Unit) {
    val running by model.running.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(label?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(label?.description.orEmpty()) }
    var colorText by rememberSaveable { mutableStateOf("#${label?.color ?: randomLabelColor()}") }
    val color = parseLabelColor(colorText)
    BottomSheet(onDismiss, title = if (label == null) "New label" else "Edit label") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(20.dp)) {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), Alignment.Center) {
                IssueLabel(name.ifBlank { "Label preview" }, color ?: "ededed")
            }
            FormField("Name", required = true) { TextInput(name, { name = it }, placeholder = "Label name") }
            FormField(
                "Description",
                error = "Descriptions can have at most $MAX_DESCRIPTION characters".takeIf { description.length > MAX_DESCRIPTION },
            ) {
                TextInput(description, { description = it }, placeholder = "Description (optional)")
            }
            FormField("Color", error = "Enter a color such as #d73a4a".takeIf { color == null }) {
                ColorInput(colorText, { colorText = it }, isError = color == null)
            }
            ColorPalette(color) { colorText = "#$it" }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button("Cancel", onDismiss)
                Button(
                    text = if (label == null) "Create label" else "Save changes",
                    onClick = { if (color != null) onSave(LabelInput(name.trim(), color, description.trim())) },
                    variant = ButtonVariant.Primary,
                    enabled = name.isNotBlank() && color != null && description.length <= MAX_DESCRIPTION,
                    loading = LabelsModel.SAVE in running,
                )
            }
        }
    }
}

@Composable
private fun ColorInput(text: String, onChange: (String) -> Unit, isError: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Octicons.Sync16, "Random color", { onChange("#${randomLabelColor()}") }, bordered = true, iconSize = 16.dp)
        TextInput(text, onChange, Modifier.weight(1f), isError = isError, monospace = true)
    }
}

@Composable
private fun ColorPalette(selected: String?, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LabelPalette.chunked(LabelPalette.size / 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { hex ->
                    val border = if (hex == selected) PrimerTheme.colors.border.accentEmphasis else PrimerTheme.colors.border.muted
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(PrimerShape)
                            .background(parseHexColor(hex) ?: PrimerTheme.colors.background.muted)
                            .border(if (hex == selected) 3.dp else 1.dp, border, PrimerShape)
                            .clickable { onSelect(hex) }
                            .semantics { contentDescription = "Color #$hex" },
                    )
                }
            }
        }
    }
}

private const val MAX_DESCRIPTION = 100
