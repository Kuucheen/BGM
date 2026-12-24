package io.github.kuucheen.bettergithub.feature.home

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route

/** Switches between the signed-in accounts. */
@Composable
fun AccountSheet(accounts: AccountManager, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val state by accounts.state.collectAsStateWithLifecycle()
    fun open(route: Route) {
        onDismiss()
        navigator.navigate(route)
    }
    BottomSheet(onDismiss, title = "Accounts") {
        state.accounts.forEach { account ->
            val isActive = account.id == state.activeId
            AccountRow(account, isActive) { if (isActive) open(Route.Me) else accounts.switchTo(account.id) }
        }
        Divider()
        ActionListItem("Add account", icon = Octicons.PersonAdd16, onClick = { open(Route.SignIn(addAccount = true)) })
        ActionListItem("Manage accounts", icon = Octicons.Gear16, onClick = { open(Route.Accounts) })
    }
}

@Composable
private fun AccountRow(account: Account, isActive: Boolean, onClick: () -> Unit) {
    ActionListItem(
        onClick = onClick,
        selected = isActive,
        leading = { Avatar(account.avatarUrl, null, size = 36.dp) },
        trailing = if (isActive) {
            { Octicon(Octicons.Check16, "Active", tint = PrimerTheme.colors.foreground.accent) }
        } else {
            null
        },
    ) {
        Text(account.name?.ifBlank { null } ?: account.login, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (account.host.name == "github.com") account.login else "${account.login} on ${account.host.name}",
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
