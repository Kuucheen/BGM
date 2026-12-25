package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages

/** The frame of a settings page. [webPath] is its address below `settings/` on github.com. */
@Composable
internal fun SettingsPage(
    title: String,
    repo: RepoId,
    webPath: String,
    model: ScreenModel,
    menu: List<MenuItem> = emptyList(),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = title,
            subtitle = "$repo",
            onBack = navigator::back,
            actions = {
                actions()
                val browser = MenuItem("Open in browser", Octicons.LinkExternal16, startsGroup = menu.isNotEmpty()) {
                    navigator.openInBrowser(navigator.settingsUrl(repo, webPath))
                }
                ActionMenu(menu + browser) { open -> KebabButton(open) }
            },
        )
        content()
    }
}

/** The scrolling content of a page made of [SettingsCard]s. */
@Composable
internal fun SettingsColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}

/** A form with its button fixed at the bottom, where the thumb is. */
@Composable
internal fun ColumnScope.SettingsForm(
    submitText: String,
    onSubmit: () -> Unit,
    canSubmit: Boolean,
    submitting: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    SettingsColumn(Modifier.weight(1f), content)
    Divider(color = PrimerTheme.colors.border.default)
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Button(submitText, onSubmit, Modifier.fillMaxWidth(), ButtonVariant.Primary, enabled = canSubmit, loading = submitting)
    }
}

internal class CardScope {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/** A heading with an explanation above a box of rows, the building block of every settings page. */
@Composable
internal fun SettingsCard(
    title: String? = null,
    description: String? = null,
    danger: Boolean = false,
    action: (@Composable () -> Unit)? = null,
    rows: CardScope.() -> Unit,
) {
    val colors = PrimerTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) SettingsHeading(title, description, action)
        BorderBox(borderColor = if (danger) colors.border.dangerEmphasis else colors.border.default) {
            CardScope().apply(rows).rows.forEachIndexed { index, row ->
                if (index > 0) Divider()
                row()
            }
        }
    }
}

@Composable
internal fun SettingsHeading(title: String, description: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, style = PrimerTheme.typography.titleMedium)
            if (description != null) MutedText(description)
        }
        action?.invoke()
    }
}

@Composable
internal fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
}

/** A setting with its current value, which can be changed after tapping it. */
@Composable
internal fun ValueRow(text: String, value: String?, onClick: (() -> Unit)?, description: String? = null, enabled: Boolean = true) {
    ActionListItem(
        onClick = onClick,
        enabled = enabled && onClick != null,
        trailing = { if (onClick != null) Octicon(Octicons.Pencil16, null, tint = PrimerTheme.colors.foreground.muted) },
    ) {
        Text(text, color = PrimerTheme.colors.foreground.default)
        if (description != null) MutedText(description)
        MutedText(value ?: "Not set")
    }
}

/** One of a few possible values. Tapping the row opens a menu with all of them. */
@Composable
internal fun <T> ChoiceRow(
    text: String,
    options: List<Choice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    ActionMenu(
        options.map { MenuItem(it.title, description = it.description, selected = it.value == selected) { onSelect(it.value) } },
    ) { open ->
        ActionListItem(
            modifier,
            onClick = open,
            enabled = enabled,
            trailing = { Octicon(Octicons.TriangleDown16, null, tint = PrimerTheme.colors.foreground.muted) },
        ) {
            Text(text)
            MutedText(options.firstOrNull { it.value == selected }?.title.orEmpty())
        }
    }
}

internal data class Choice<T>(val value: T, val title: String, val description: String? = null)

/** Radio buttons for settings where all options should be visible. */
internal fun <T> CardScope.choices(options: List<Choice<T>>, selected: T?, enabled: Boolean = true, onSelect: (T) -> Unit) {
    options.forEach { option ->
        row {
            ActionListItem(
                onClick = { onSelect(option.value) },
                enabled = enabled,
                leading = { RadioButton(option.value == selected, null, enabled = enabled) },
                verticalAlignment = Alignment.Top,
            ) {
                Text(option.title)
                if (option.description != null) MutedText(option.description)
            }
        }
    }
}

/** A checkbox as a row of a card. */
@Composable
internal fun CardCheckbox(
    text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
) =
    CheckboxRow(text, checked, onChange, modifier.padding(horizontal = 16.dp, vertical = 6.dp), enabled = enabled)

/** A row that leads to a page GitHub has no API for. */
@Composable
internal fun WebsiteRow(text: String, repo: RepoId, webPath: String = "", description: String? = null, icon: ImageVector? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        text = text,
        description = description,
        icon = icon,
        onClick = { navigator.openInBrowser(navigator.settingsUrl(repo, webPath)) },
        trailing = { Octicon(Octicons.LinkExternal16, "Opens in the browser", tint = PrimerTheme.colors.foreground.muted) },
    )
}

/** An action with its consequences explained, as in the danger zone. */
@Composable
internal fun ExplainedAction(
    title: String, description: String, button: String, onClick: () -> Unit, danger: Boolean = true, running: Boolean = false,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(4.dp)) {
        Text(title, style = PrimerTheme.typography.titleSmall)
        MutedText(description)
        Button(button, onClick, variant = if (danger) ButtonVariant.Danger else ButtonVariant.Default, loading = running)
    }
}

/** A label with colored text in front, for the state of something. */
@Composable
internal fun StatusText(text: String, icon: ImageVector, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Octicon(icon, null, tint = color)
        Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** A change that makes the repository less safe, costs money or can't be taken back, so it is only made after asking. */
internal class RiskyChange(val title: String, val text: String, val button: String, val make: () -> Unit)

@Composable
internal fun RiskyChangeDialog(change: RiskyChange?, onDismiss: () -> Unit) {
    if (change != null) ConfirmDialog(change.title, change.text, change.button, change.make, onDismiss, danger = true)
}

/** Asks for one line of text instead of [initial]. The input starts with [start], such as a text that could not be saved. */
@Composable
internal fun PromptDialog(
    title: String,
    label: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    initial: String = "",
    hint: String? = null,
    placeholder: String = "",
    minLines: Int = 1,
    allowEmpty: Boolean = false,
    start: String = initial,
    isValid: (String) -> Boolean = { true },
) {
    var text by rememberSaveable { mutableStateOf(start) }
    val value = text.trim()
    PrimerDialog(
        title = title,
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                confirmText,
                onClick = {
                    onDismiss()
                    onConfirm(value)
                },
                variant = ButtonVariant.Primary,
                enabled = value != initial && (allowEmpty || value.isNotEmpty()) && isValid(value),
            )
        },
    ) {
        FormField(label, hint = hint) { TextInput(text, { text = it }, placeholder = placeholder, minLines = minLines) }
    }
}

/** Placeholder for pages made of cards. */
@Composable
internal fun CardsPlaceholder() {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(24.dp)) {
        repeat(3) { index ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBox(Modifier.size(width = 180.dp, height = 18.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(if (index == 1) 180.dp else 96.dp))
            }
        }
    }
}

/** Loads again when the user comes back from a screen that may have changed something. */
@Composable
internal fun OnReturn(refresh: () -> Unit) {
    var seen by rememberSaveable { mutableStateOf(false) }
    val alreadySeen = remember { seen }
    LaunchedEffect(Unit) {
        if (alreadySeen) refresh()
        seen = true
    }
}

/** Leaves a page after its subject was saved or deleted. */
@Composable
internal fun CloseWhenDone(model: SettingsModel) {
    val navigator = LocalNavigator.current
    val done by model.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) navigator.back() }
}
