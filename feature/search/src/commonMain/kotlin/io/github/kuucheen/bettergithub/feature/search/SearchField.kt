package io.github.kuucheen.bettergithub.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** A search field that gives control over the cursor, which has to move when a suggestion completes the text. */
@Composable
fun SearchField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PrimerTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = PrimerTheme.typography.bodyMedium.copy(color = colors.foreground.default),
        singleLine = true,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { onSearch() },
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.foreground.accent),
        decorationBox = { field ->
            Row(
                searchFrame(if (focused) 2 else 1, if (focused) colors.border.accentEmphasis else colors.border.default).padding(start = 12.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                Octicon(Octicons.Search16, null, tint = colors.foreground.muted)
                Box(Modifier.weight(1f)) {
                    if (value.text.isEmpty()) SearchPlaceholder()
                    field()
                }
                if (value.text.isEmpty()) {
                    Box(Modifier.size(4.dp))
                } else {
                    IconButton(Octicons.XCircleFill16, "Clear", onClear, iconSize = 16.dp)
                }
            }
        },
    )
}

/** Shows the beginning of a long query instead of scrolling to an invisible cursor at its end. */
@Composable
fun SearchButton(query: String, onClick: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    val colors = PrimerTheme.colors
    Row(
        modifier.then(searchFrame(1, colors.border.default))
            .clickable(role = Role.Button, onClickLabel = "Edit search", onClick = onClick)
            .padding(start = 12.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Search16, null, tint = colors.foreground.muted)
        Text(query, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(Octicons.XCircleFill16, "Clear", onClear, iconSize = 16.dp)
    }
}

@Composable
private fun SearchPlaceholder() {
    Text("Search or jump to…", color = PrimerTheme.colors.foreground.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun searchFrame(borderWidth: Int, borderColor: Color): Modifier = Modifier
    .fillMaxWidth()
    .heightIn(min = 44.dp)
    .clip(PrimerShape)
    .background(PrimerTheme.colors.background.default)
    .border(borderWidth.dp, borderColor, PrimerShape)
