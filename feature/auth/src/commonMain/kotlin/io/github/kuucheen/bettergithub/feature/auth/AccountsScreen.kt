package io.github.kuucheen.bettergithub.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AccountsScreen(model: AccountsModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val state by model.state.collectAsStateWithLifecycle()
    val access by model.access.collectAsStateWithLifecycle()
    val replacement by model.replacement.collectAsStateWithLifecycle()
    var signingOut by remember { mutableStateOf<Account?>(null) }
    var inspected by remember { mutableStateOf<Account?>(null) }
    ShowMessages(model)
    Column {
        TopBar("Accounts", onBack = navigator::back)
        LazyColumn {
            items(state.accounts, key = { it.id }) { account ->
                AccountRow(
                    account = account,
                    active = account.id == state.activeId,
                    access = access[account.id],
                    onSwitch = { model.switchTo(account) },
                    onShowPermissions = { inspected = account },
                    onReplaceToken = { model.startReplacing(account) },
                    onSignOut = { signingOut = account },
                )
                Divider()
            }
            item { ActionListItem("Add account", icon = Octicons.Plus16, onClick = { navigator.navigate(Route.SignIn(addAccount = true)) }) }
        }
    }
    signingOut?.let { account ->
        ConfirmDialog(
            title = "Sign out of ${account.login}?",
            text = "The token and everything stored for this account are removed from this device. " +
                "The token stays valid until you revoke it on GitHub.",
            confirmText = "Sign out",
            onConfirm = { model.signOut(account) },
            onDismiss = { signingOut = null },
            danger = true,
        )
    }
    inspected?.let { account ->
        PermissionsSheet(account, access[account.id], onDismiss = { inspected = null }) {
            inspected = null
            model.startReplacing(account)
        }
    }
    replacement?.let { ReplaceTokenSheet(it, model) }
}

@Composable
private fun AccountRow(
    account: Account,
    active: Boolean,
    access: TokenAccess?,
    onSwitch: () -> Unit,
    onShowPermissions: () -> Unit,
    onReplaceToken: () -> Unit,
    onSignOut: () -> Unit,
) {
    val navigator = LocalNavigator.current
    ActionListItem(
        onClick = if (active) null else onSwitch,
        leading = { Avatar(account.avatarUrl, null, size = 40.dp) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) Octicon(Octicons.CheckCircleFill16, "Active account", tint = PrimerTheme.colors.foreground.accent, size = 20.dp)
                ActionMenu(
                    listOf(
                        MenuItem("Permissions", Octicons.ShieldLock16, onClick = onShowPermissions),
                        MenuItem("Replace token", Octicons.Key16, onClick = onReplaceToken),
                        MenuItem("Manage tokens on ${account.host.name}", Octicons.LinkExternal16) {
                            navigator.openInBrowser("${account.host.webUrl}/settings/tokens")
                        },
                        MenuItem("Sign out", Octicons.SignOut16, danger = true, startsGroup = true, onClick = onSignOut),
                    ),
                ) { open -> KebabButton(open) }
            }
        },
    ) {
        Text(account.name?.ifBlank { null } ?: account.login, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            "${account.login} · ${account.host.name}",
            style = PrimerTheme.typography.bodySmall,
            color = PrimerTheme.colors.foreground.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (access != null) AccessSummary(account, access)
    }
}

@Composable
private fun AccessSummary(account: Account, access: TokenAccess) {
    val colors = PrimerTheme.colors.foreground
    val modifier = Modifier.padding(top = 4.dp)
    when (access) {
        TokenAccess.Rejected -> IconText("Sign-in expired. Replace the token.", Octicons.Alert16, modifier, color = colors.danger)
        is TokenAccess.Working -> {
            val missing = access.scopes?.let(account.host::missingScopes)
            when {
                missing == null -> IconText("Fine-grained token", Octicons.Key16, modifier)
                missing.isEmpty() -> IconText("All permissions", Octicons.ShieldCheck16, modifier, iconColor = colors.success)
                else -> IconText(plural(missing.size, "missing permission"), Octicons.Alert16, modifier, iconColor = colors.attention)
            }
        }
    }
}

@Composable
private fun PermissionsSheet(account: Account, access: TokenAccess?, onDismiss: () -> Unit, onReplaceToken: () -> Unit) {
    BottomSheet(onDismiss, title = "Permissions of ${account.login}") {
        Column(Modifier.padding(vertical = 12.dp)) {
            val scopes = (access as? TokenAccess.Working)?.scopes
            if (scopes != null) {
                val missing = account.host.missingScopes(scopes)
                (missing + (account.host.scopes() - missing.toSet())).forEach { scope -> GrantedScope(scope, granted = scope !in missing) }
            } else {
                Text(
                    when (access) {
                        null -> "The permissions couldn't be loaded. Check your connection."
                        TokenAccess.Rejected -> "GitHub no longer accepts this token. It has expired or was revoked."
                        is TokenAccess.Working ->
                            "This is a fine-grained token. GitHub doesn't reveal which permissions it has, " +
                                "but you can look them up in the settings on ${account.host.name}."
                    },
                    Modifier.padding(horizontal = 16.dp),
                )
            }
            Button("Replace token", onReplaceToken, Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, end = 16.dp), leadingIcon = Octicons.Key16)
        }
    }
}

@Composable
private fun GrantedScope(scope: AccessScope, granted: Boolean) {
    val colors = PrimerTheme.colors.foreground
    ScopeRow(scope) {
        Octicon(
            if (granted) Octicons.Check16 else Octicons.X16,
            if (granted) "Granted" else "Missing",
            Modifier.padding(top = 2.dp),
            tint = if (granted) colors.success else colors.danger,
        )
    }
}

@Composable
private fun ReplaceTokenSheet(replacement: TokenReplacement, model: AccountsModel) {
    BottomSheet(onDismiss = model::stopReplacing, title = "Replace token of ${replacement.account.login}") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            CreateToken(replacement.account.host)
            TokenForm("Replace token", replacement.busy, replacement.error, model::replaceToken)
        }
    }
}
