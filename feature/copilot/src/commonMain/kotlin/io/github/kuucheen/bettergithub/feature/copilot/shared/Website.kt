package io.github.kuucheen.bettergithub.feature.copilot.shared

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.Navigator

/** Copilot Chat has no public API, so the app can only point to it. */
internal const val COPILOT_CHAT_URL = "https://github.com/copilot"

/** A row for something that only exists on the website. */
@Composable
internal fun WebsiteRow(text: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ActionListItem(text, modifier, description = description, icon = Octicons.Globe16, onClick = onClick) {
        Octicon(Octicons.LinkExternal16, null, tint = PrimerTheme.colors.foreground.muted)
    }
}

internal fun Navigator.shareItems(url: String): List<MenuItem> = listOf(
    MenuItem("Share", Octicons.ShareAndroid16) { share(url) },
    MenuItem("Open in browser", Octicons.LinkExternal16) { openInBrowser(url) },
)
