package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages

/** The frame of a page of the settings, with a button that opens the same page on the website. */
@Composable
internal fun OrgSettingsPage(
    org: String,
    section: OrgSettingsSection,
    model: ScreenModel,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar(section.title, subtitle = org, onBack = navigator::back) {
            actions()
            val openWebsite = { navigator.openInBrowser(navigator.settingsUrl(org, section.path)) }
            IconButton(Octicons.LinkExternal16, "Open in browser", openWebsite, iconSize = 18.dp)
        }
        content()
    }
}

/** The scrolling content of a page made of [SettingsCard]s. */
@Composable
internal fun SettingsColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(16.dp),
        Arrangement.spacedBy(24.dp),
        content = content,
    )
}

/** A heading with an explanation above a box. */
@Composable
internal fun SettingsCard(title: String, description: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = PrimerTheme.typography.titleMedium)
            if (description != null) MutedText(description)
        }
        BorderBox(content = content)
    }
}

/** A [SettingsCard] with one row for each of the [items]. */
@Composable
internal fun <T> SettingsCard(title: String, items: List<T>, description: String? = null, row: @Composable (T) -> Unit) {
    SettingsCard(title, description) {
        items.forEachIndexed { index, item ->
            if (index > 0) Divider()
            row(item)
        }
    }
}

@Composable
internal fun MutedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
}

/** Something that can be read here, but not changed. */
@Composable
internal fun ValueRow(text: String, value: String) {
    ActionListItem(text, trailing = { Text(value, color = PrimerTheme.colors.foreground.muted) })
}

/** One of the values a setting can have. [value] is its name in the REST API. */
internal data class Choice(val value: String, val title: String, val description: String? = null)

/** A setting with a few possible values. Tapping the row opens a menu with all of them. */
@Composable
internal fun ChoiceRow(text: String, options: List<Choice>, selected: String, onSelect: (Choice) -> Unit) {
    ActionMenu(
        options.map { option -> MenuItem(option.title, description = option.description, selected = option.value == selected) { onSelect(option) } },
    ) { open ->
        ActionListItem(onClick = open, trailing = { Octicon(Octicons.TriangleDown16, null, tint = PrimerTheme.colors.foreground.muted) }) {
            Text(text)
            MutedText(options.firstOrNull { it.value == selected }?.title ?: selected)
        }
    }
}

/** A row that leads to a part of the settings which can only be changed on the website. */
@Composable
internal fun WebsiteRow(text: String, org: String, path: String, description: String? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        text,
        description = description,
        onClick = { navigator.openInBrowser(navigator.settingsUrl(org, path)) },
        trailing = { Octicon(Octicons.LinkExternal16, "Opens in the browser", tint = PrimerTheme.colors.foreground.muted) },
    )
}

/** Shown instead of a page that GitHub doesn't tell the user anything about. */
@Composable
internal fun NotAvailable(org: String, section: OrgSettingsSection, title: String, description: String) {
    val navigator = LocalNavigator.current
    Blankslate(title, description = description, icon = Octicons.Lock24) {
        val open = { navigator.openInBrowser(navigator.settingsUrl(org, section.path)) }
        Button("Open on the web", open, trailingIcon = Octicons.LinkExternal16)
    }
}

@Composable
internal fun CardsPlaceholder() {
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(24.dp)) {
        repeat(3) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonText(width = 180.dp)
                SkeletonBox(Modifier.fillMaxWidth().height(110.dp))
            }
        }
    }
}
