package io.github.kuucheen.bettergithub.feature.copilot.codespaces

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.feature.copilot.shared.WebsiteRow

private const val SECRETS_URL = "https://github.com/settings/codespaces"

/** Names of the secrets all codespaces of the user get. GitHub never shows their values. */
@Composable
internal fun SecretList(model: CodespacesModel) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf<CodespaceSecret?>(null) }
    PagedList(
        pager = model.secrets,
        key = CodespaceSecret::name,
        header = {
            item(key = "website") {
                WebsiteRow("Add or change secrets", "In your Codespaces settings on github.com", { navigator.openInBrowser(SECRETS_URL) })
                Divider()
            }
        },
        empty = { Blankslate("No secrets", description = "Secrets are environment variables in all of your codespaces.", icon = Octicons.Key24) },
    ) { secret ->
        ActionListItem(
            leading = { Octicon(Octicons.Lock16, null, tint = PrimerTheme.colors.foreground.muted) },
            trailing = { IconButton(Octicons.Trash16, "Delete ${secret.name}", { deleting = secret }, iconSize = Octicons.Trash16.defaultWidth) },
        ) {
            Text(secret.name, style = PrimerTheme.typography.codeInline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${secret.visibility.title} · Updated ${secret.updatedAt.relativeTime()}",
                style = PrimerTheme.typography.caption,
                color = PrimerTheme.colors.foreground.muted,
            )
        }
    }
    deleting?.let { secret ->
        ConfirmDialog(
            title = "Delete ${secret.name}?",
            text = "Your codespaces can't use it any more after their next restart.",
            confirmText = "Delete secret",
            onConfirm = { model.deleteSecret(secret) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}
