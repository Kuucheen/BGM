package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.common.formatDateTime
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun SettingsScreen(
    model: SettingsModel = koinViewModel(),
    settings: AppSettings = koinInject(),
    app: AppInfo = koinInject(),
) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack = navigator::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            AccountRow(model.account)
            Divider()
            AppGroup(settings, app)
            Divider()
            GitHubAccountGroup()
            Divider()
            WebsiteGroup(model.webUrl)
            Divider()
            DataGroup(model)
            Divider()
            NavigationRow("About", Octicons.Info16, { navigator.navigate(Route.About) }, value = app.version.ifEmpty { null })
        }
    }
}

@Composable
private fun AccountRow(account: Account?) {
    val navigator = LocalNavigator.current
    val open = { navigator.navigate(Route.Accounts) }
    if (account == null) {
        NavigationRow("Accounts", Octicons.People16, open)
        return
    }
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(
        onClick = open,
        leading = { Avatar(account.avatarUrl, null, size = 48.dp) },
        trailing = { Octicon(Octicons.ChevronRight16, null, tint = muted) },
    ) {
        val name = account.name?.ifBlank { null } ?: account.login
        Text(name, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val details = "${account.login} · ${account.host.name}"
        Text(details, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Switch or manage accounts", style = PrimerTheme.typography.bodySmall, color = muted)
    }
}

@Composable
private fun AppGroup(settings: AppSettings, app: AppInfo) {
    val navigator = LocalNavigator.current
    val colorMode by settings.colorMode.flow.collectAsStateWithLifecycle()
    val openLinks by settings.openLinksInApp.flow.collectAsStateWithLifecycle()
    val appIcon by settings.appIcon.flow.collectAsStateWithLifecycle()
    var editingCode by remember { mutableStateOf(false) }
    var choosingIcon by remember { mutableStateOf(false) }
    SectionHeader("App")
    NavigationRow("Appearance", Octicons.Paintbrush16, { navigator.navigate(Route.Appearance) }, value = colorMode.title)
    NavigationRow("App icon", Octicons.DeviceMobile16, { choosingIcon = true }, value = AppIcon.named(appIcon).name)
    NavigationRow("Code", Octicons.Code16, { editingCode = true })
    NavigationRow("Notifications", Octicons.Bell16, { navigator.navigate(Route.NotificationSettings) })
    SwitchRow(
        text = "Open GitHub links in the app",
        checked = openLinks,
        onCheckedChange = { settings.openLinksInApp.value = it },
        description = "Turn off to open links to GitHub pages in the browser.",
        icon = Octicons.Link16,
    )
    app.openLinkSettings?.let { open ->
        ActionListItem(
            text = "Links from other apps",
            description = "Android only passes them on after you add github.com to the supported links of this app.",
            icon = Octicons.LinkExternal16,
            onClick = open,
        )
    }
    if (editingCode) CodeSettingsSheet(settings, onDismiss = { editingCode = false })
    if (choosingIcon) AppIconSheet(settings, onDismiss = { choosingIcon = false })
}

@Composable
private fun GitHubAccountGroup() {
    val navigator = LocalNavigator.current
    SectionHeader("GitHub account")
    NavigationRow("Public profile", Octicons.Person16, { navigator.navigate(Route.EditProfile) })
    NavigationRow("Social accounts", Octicons.Mention16, { navigator.navigate(Route.SocialAccounts) })
    NavigationRow("Emails", Octicons.Mail16, { navigator.navigate(Route.Emails) })
    NavigationRow("SSH and GPG keys", Octicons.Key16, { navigator.navigate(Route.Keys) })
    NavigationRow("Invitations", Octicons.PersonAdd16, { navigator.navigate(Route.Invitations) })
    NavigationRow("Blocked users", Octicons.Blocked16, { navigator.navigate(Route.BlockedUsers) })
    NavigationRow("Saved replies", Octicons.Reply16, { navigator.navigate(Route.SavedReplies) })
    NavigationRow("Billing and usage", Octicons.CreditCard16, { navigator.navigate(Route.Billing) })
}

/** GitHub has no API for these pages. */
@Composable
private fun WebsiteGroup(webUrl: String) {
    SectionHeader("On the website")
    WebRow("Password and authentication", Octicons.ShieldLock16, "$webUrl/settings/security")
    WebRow("Sessions", Octicons.Broadcast16, "$webUrl/settings/sessions")
    WebRow("Applications", Octicons.Apps16, "$webUrl/settings/applications")
    WebRow("Personal access tokens", Octicons.KeyAsterisk16, "$webUrl/settings/tokens")
}

/** A row that opens a page in the browser and says so with its icon. */
@Composable
internal fun WebRow(text: String, icon: ImageVector, url: String, description: String? = null) {
    val navigator = LocalNavigator.current
    ActionListItem(
        text = text,
        description = description,
        icon = icon,
        onClick = { navigator.openInBrowser(url) },
        trailing = { Octicon(Octicons.LinkExternal16, "Opens in the browser", tint = PrimerTheme.colors.foreground.muted) },
    )
}

@Composable
private fun DataGroup(model: SettingsModel) {
    val size by model.cacheSize.state.collectAsStateWithLifecycle()
    val limits by model.rateLimits.state.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var showLimits by remember { mutableStateOf(false) }
    SectionHeader("Data")
    ActionListItem(
        text = "Stored for offline use",
        description = size.valueOrNull?.let(::formatBytes) ?: "Calculating…",
        icon = Octicons.Database16,
        trailing = {
            Button(
                text = "Clear",
                onClick = model::clearCache,
                size = ButtonSize.Small,
                enabled = (size.valueOrNull ?: 0) > 0,
                loading = SettingsModel.CLEAR_CACHE in running,
            )
        },
    )
    NavigationRow(
        text = "API rate limit",
        icon = Octicons.Meter16,
        onClick = { showLimits = true },
        value = limits.valueOrNull?.let { "${formatNumber(it.core.remaining)} left" },
    )
    if (showLimits) RateLimitSheet(limits, onDismiss = { showLimits = false })
}

@Composable
private fun RateLimitSheet(state: LoadState<RateLimits>, onDismiss: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    BottomSheet(onDismiss, title = "API rate limit") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(20.dp)) {
            Text("GitHub limits how many requests all apps together can make for your account.", color = muted)
            when (state) {
                LoadState.Loading -> Text("Loading…", color = muted)
                is LoadState.Failed -> Text(state.error.message, color = muted)
                is LoadState.Loaded -> {
                    RateLimitMeter("REST", state.value.core)
                    state.value.graphql?.let { RateLimitMeter("GraphQL", it) }
                    state.value.search?.let { RateLimitMeter("Search", it) }
                }
            }
        }
    }
}

@Composable
private fun RateLimitMeter(name: String, usage: RateLimitUsage) {
    val colors = PrimerTheme.colors
    val left = if (usage.limit == 0) 0f else usage.remaining.toFloat() / usage.limit
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(name, style = PrimerTheme.typography.titleSmall)
            Text("${formatNumber(usage.remaining)} of ${formatNumber(usage.limit)} left")
        }
        ProgressBar(left, color = if (left < 0.1f) colors.background.dangerEmphasis else colors.background.accentEmphasis)
        Text("Resets on ${usage.resetAt.formatDateTime()}", style = PrimerTheme.typography.caption, color = colors.foreground.muted)
    }
}
