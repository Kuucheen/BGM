package io.github.kuucheen.bettergithub.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

/** What a [FormField] tells screen readers about the input inside it. */
private class FieldInfo(val label: String, val error: String?)

private val LocalFieldInfo = compositionLocalOf<FieldInfo?> { null }

@Composable
private fun Modifier.describedByField(): Modifier {
    val field = LocalFieldInfo.current ?: return this
    return semantics {
        contentDescription = field.label
        field.error?.let { error(it) }
    }
}

/** A label above an input, with an optional hint and error below it. */
@Composable
fun FormField(
    label: String,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    hint: String? = null,
    error: String? = null,
    content: @Composable () -> Unit,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (required) "$label *" else label, style = PrimerTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        CompositionLocalProvider(LocalFieldInfo provides FieldInfo(label, error), content = content)
        when {
            error != null -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Octicon(Octicons.AlertFill12, null, tint = PrimerTheme.colors.foreground.danger, size = 12.dp)
                Text(error, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.danger)
            }
            hint != null -> Text(hint, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
        }
    }
}

/** A single or multi line text input. Multi line when [minLines] is larger than one. */
@Composable
fun TextInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (minLines == 1) 1 else Int.MAX_VALUE,
    monospace: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onSubmit: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    // Like the text field for plain strings, except that the cursor starts behind the text and not in front of it.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    var reported by remember(value) { mutableStateOf(value) }
    BasicTextField(
        value = field.copy(text = value),
        onValueChange = {
            field = it
            if (it.text != reported) {
                reported = it.text
                onValueChange(it.text)
            }
        },
        modifier = modifier.fillMaxWidth().describedByField(),
        enabled = enabled,
        textStyle = inputTextStyle(monospace, enabled),
        singleLine = maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(capitalization(minLines, monospace), keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions { onSubmit?.invoke() ?: defaultKeyboardAction(imeAction) },
        visualTransformation = visualTransformation,
        interactionSource = interactions,
        cursorBrush = SolidColor(PrimerTheme.colors.foreground.accent),
        decorationBox = { InputDecoration(value.isEmpty(), placeholder, leadingIcon, trailing, focused, enabled, isError, minLines > 1, it) },
    )
}

/** [TextInput] with control over the cursor, for editors that insert text. */
@Composable
fun TextInput(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (minLines == 1) 1 else Int.MAX_VALUE,
    monospace: Boolean = false,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().describedByField(),
        enabled = enabled,
        textStyle = inputTextStyle(monospace, enabled),
        singleLine = maxLines == 1,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = KeyboardOptions(capitalization(minLines, monospace)),
        interactionSource = interactions,
        cursorBrush = SolidColor(PrimerTheme.colors.foreground.accent),
        decorationBox = { field -> InputDecoration(value.text.isEmpty(), placeholder, null, null, focused, enabled, false, minLines > 1, field) },
    )
}

/** Long inputs are for prose. Names, filters and code are entered as they are. */
private fun capitalization(minLines: Int, monospace: Boolean): KeyboardCapitalization =
    if (minLines > 1 && !monospace) KeyboardCapitalization.Sentences else KeyboardCapitalization.Unspecified

@Composable
private fun inputTextStyle(monospace: Boolean, enabled: Boolean): TextStyle {
    val base = if (monospace) PrimerTheme.typography.codeBlock else PrimerTheme.typography.bodyMedium
    return base.copy(color = if (enabled) PrimerTheme.colors.foreground.default else PrimerTheme.colors.control.fgDisabled)
}

@Composable
private fun InputDecoration(
    empty: Boolean,
    placeholder: String,
    leadingIcon: ImageVector?,
    trailing: (@Composable () -> Unit)?,
    focused: Boolean,
    enabled: Boolean,
    isError: Boolean,
    multiline: Boolean,
    field: @Composable () -> Unit,
) {
    val colors = PrimerTheme.colors
    val border = when {
        isError -> colors.control.borderDanger
        focused -> colors.border.accentEmphasis
        else -> colors.control.border
    }
    Row(
        modifier = Modifier
            .clip(PrimerShape)
            .background(if (enabled) colors.background.default else colors.control.bgDisabled)
            .border(if (focused) 2.dp else 1.dp, border, PrimerShape)
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = if (trailing == null) 12.dp else 0.dp)
            .padding(vertical = if (multiline) 10.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) Octicon(leadingIcon, null, tint = colors.control.icon)
        Box(Modifier.weight(1f)) {
            if (empty) Text(placeholder, color = colors.control.fgPlaceholder, maxLines = if (multiline) Int.MAX_VALUE else 1)
            field()
        }
        trailing?.invoke()
    }
}

/** A search box with a magnifier and a clear button. */
@Composable
fun SearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    onSearch: (() -> Unit)? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    TextInput(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focus),
        placeholder = placeholder,
        leadingIcon = Octicons.Search16,
        trailing = if (query.isEmpty()) {
            null
        } else {
            {
                IconButton(
                    Octicons.XCircleFill16,
                    "Clear",
                    onClick = {
                        onQueryChange("")
                        focus.requestFocus()
                        keyboard?.show()
                    },
                    modifier = Modifier.size(44.dp),
                    iconSize = 16.dp,
                )
            }
        },
        imeAction = ImeAction.Search,
        onSubmit = {
            keyboard?.hide()
            onSearch?.invoke()
        },
    )
}

@Composable
fun Checkbox(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val toggle = if (onCheckedChange == null) {
        Modifier.showsState(checked, Role.Checkbox)
    } else {
        Modifier.toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
    }
    CheckMark(ToggleableState(checked), enabled, modifier.then(toggle))
}

/** Lets screen readers announce the state together with the row around it, which is what reacts to taps. */
private fun Modifier.showsState(checked: Boolean, role: Role): Modifier = semantics {
    toggleableState = ToggleableState(checked)
    this.role = role
}

/** A checkbox that can also be partly checked. */
@Composable
fun TriStateCheckbox(state: ToggleableState, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    CheckMark(state, enabled, modifier.triStateToggleable(state, enabled = enabled, role = Role.Checkbox, onClick = onClick))
}

@Composable
private fun CheckMark(state: ToggleableState, enabled: Boolean, modifier: Modifier) {
    val colors = PrimerTheme.colors
    val shape = RoundedCornerShape(3.dp)
    val on = state != ToggleableState.Off
    Box(modifier.padding(4.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(18.dp)
                .background(if (!on) colors.background.default else if (enabled) colors.control.checkedBg else colors.foreground.disabled, shape)
                .border(1.dp, if (on) colors.control.checkedBg else colors.control.borderEmphasis, shape),
            contentAlignment = Alignment.Center,
        ) {
            if (on) {
                val icon = if (state == ToggleableState.On) Octicons.Check16 else Octicons.Dash16
                Octicon(icon, null, tint = colors.control.checkedFg, size = 14.dp)
            }
        }
    }
}

@Composable
fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = PrimerTheme.colors
    val select = if (onClick == null) {
        Modifier.semantics {
            this.selected = selected
            role = Role.RadioButton
        }
    } else {
        Modifier.selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
    }
    Box(modifier.then(select).padding(4.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(18.dp).border(if (selected) 5.dp else 1.dp, if (selected) colors.control.checkedBg else colors.control.borderEmphasis, CircleShape),
        )
    }
}

@Composable
fun ToggleSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = PrimerTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = if (onCheckedChange == null) modifier.showsState(checked, Role.Switch) else modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.control.knobChecked,
            checkedTrackColor = colors.control.checkedBg,
            checkedBorderColor = colors.control.checkedBg,
            uncheckedThumbColor = colors.control.trackIcon,
            uncheckedTrackColor = colors.control.track,
            uncheckedBorderColor = colors.control.borderEmphasis,
        ),
    )
}

/** A settings row with a switch. The whole row can be tapped. */
@Composable
fun SwitchRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    ActionListItem(
        text = text,
        modifier = modifier,
        description = description,
        icon = icon,
        enabled = enabled,
        onClick = { onCheckedChange(!checked) },
        trailing = { ToggleSwitch(checked, null, enabled = enabled) },
    )
}

/** A row with a checkbox. The whole row can be tapped. */
@Composable
fun CheckboxRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, description: String? = null, enabled: Boolean = true) {
    Row(
        modifier = modifier.fillMaxWidth().clip(PrimerShape)
            .toggleable(checked, enabled, Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Checkbox(checked, null, enabled = enabled)
        Column(Modifier.weight(1f).padding(top = 2.dp)) {
            Text(
                text,
                color = if (enabled) Color.Unspecified else PrimerTheme.colors.foreground.disabled,
                fontWeight = if (description != null) FontWeight.SemiBold else FontWeight.Normal,
            )
            if (description != null) Text(description, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
        }
    }
}
