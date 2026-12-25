package io.github.kuucheen.bettergithub.feature.notifications.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.ToggleSwitch
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.SubscriptionState
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPermission
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences.Companion.entries
import kotlinx.datetime.LocalTime
import org.koin.compose.viewmodel.koinViewModel

private val tabs = listOf(NavTab("Notifications", Octicons.Bell16), NavTab("Watching", Octicons.Eye16))

@Composable
internal fun NotificationSettingsScreen() {
    val navigator = LocalNavigator.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Notification settings", onBack = navigator::back, divider = false)
        UnderlineNav(tabs, tab, { tab = it })
        if (tab == 0) SystemNotifications() else WatchedRepositories()
    }
}

@Composable
private fun SystemNotifications(model: NotificationSettingsModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
        model.platform?.let { DeviceSettings(model, it) }
        SectionHeader("On github.com")
        val url = navigator.webUrl(Route.NotificationSettings)
        NavigationRow("Email and web notifications", Octicons.Mail16, { url?.let(navigator::openInBrowser) }, value = "Website")
        Text(
            "GitHub has no API for these settings, so they open in the browser.",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = PrimerTheme.typography.caption,
            color = PrimerTheme.colors.foreground.muted,
        )
    }
}

@Composable
private fun DeviceSettings(model: NotificationSettingsModel, platform: NotificationPlatform) {
    val preferences = model.preferences
    val enabled by preferences.enabled.flow.collectAsStateWithLifecycle()
    val permission by platform.permission.collectAsStateWithLifecycle()
    SwitchRow(
        "Notifications on this device",
        enabled,
        model::setEnabled,
        icon = Octicons.Bell16,
        description = "GitHub offers no push notifications to other apps. This app looks for news in the background instead, so they can arrive a little later.",
    )
    if (!enabled) return
    if (permission != NotificationPermission.Granted) {
        Banner(
            "Your device doesn't let this app show notifications yet.",
            Modifier.padding(16.dp),
            BannerVariant.Warning,
            action = { Button(if (permission == NotificationPermission.NotAsked) "Allow" else "Open system settings", platform::requestPermission) },
        )
    }
    IntervalRow(preferences, model::setInterval)
    QuietHours(model, preferences)
    NavigationRow("Sound and vibration", Octicons.Unmute16, platform::openSystemSettings, value = "System")
    Divider()
    SectionHeader("Notify me about")
    val muted by preferences.mutedCategories.flow.collectAsStateWithLifecycle()
    val participatingOnly by preferences.participatingOnly.flow.collectAsStateWithLifecycle()
    ReasonCategory.entries.forEach { category ->
        val wanted = if (category == ReasonCategory.Watching) !participatingOnly else category.name !in muted.entries()
        SwitchRow(category.title, wanted, { model.setCategory(category, it) }, description = category.description)
    }
    Divider()
    AccountRows(model)
}

@Composable
private fun AccountRows(model: NotificationSettingsModel) {
    val accounts by model.accounts.state.collectAsStateWithLifecycle()
    val muted by model.preferences.mutedAccounts.flow.collectAsStateWithLifecycle()
    if (accounts.accounts.size < 2) return
    SectionHeader("Accounts")
    accounts.accounts.forEach { account ->
        val wanted = account.id !in muted.entries()
        ActionListItem(
            onClick = { model.setAccount(account, !wanted) },
            leading = { Avatar(account.avatarUrl, null, size = 24.dp) },
            trailing = { ToggleSwitch(wanted, null) },
        ) {
            Text(account.login)
            Text(account.host.name, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
        }
    }
    Divider()
}

@Composable
private fun IntervalRow(preferences: NotificationPreferences, onChange: (Int) -> Unit) {
    val interval by preferences.intervalMinutes.flow.collectAsStateWithLifecycle()
    val items = NotificationPreferences.intervals.map { MenuItem(intervalText(it), selected = it == interval, onClick = { onChange(it) }) }
    ActionMenu(items) { open ->
        NavigationRow("Look for news", Octicons.Sync16, open, value = "Every ${intervalText(interval)}")
    }
}

private fun intervalText(minutes: Int) = if (minutes < 60) plural(minutes, "minute") else plural(minutes / 60, "hour").removePrefix("1 ")

@Composable
private fun QuietHours(model: NotificationSettingsModel, preferences: NotificationPreferences) {
    val enabled by preferences.quietHours.flow.collectAsStateWithLifecycle()
    SwitchRow(
        "Quiet hours",
        enabled,
        { model.set(preferences.quietHours, it) },
        icon = Octicons.Moon16,
        description = "Nothing arrives during this time. What you missed is shown afterwards.",
    )
    if (enabled) {
        TimeRow("From", preferences.quietFrom, model)
        TimeRow("Until", preferences.quietUntil, model)
    }
}

@Composable
private fun TimeRow(title: String, preference: Preference<Int>, model: NotificationSettingsModel) {
    val minutes by preference.flow.collectAsStateWithLifecycle()
    var picking by remember { mutableStateOf(false) }
    NavigationRow(title, Octicons.Clock16, { picking = true }, value = timeText(minutes))
    if (picking) {
        SelectPanel(
            title = title,
            items = List(48) { it * 30 },
            selected = setOf(minutes),
            onApply = { model.set(preference, it.single()) },
            onDismiss = { picking = false },
            searchText = ::timeText,
            multiSelect = false,
        ) { Text(timeText(it)) }
    }
}

private fun timeText(minutes: Int) = LocalTime(minutes / 60, minutes % 60).toString()

@Composable
private fun WatchedRepositories(model: WatchingModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    ShowMessages(model)
    PagedList(
        model.repos,
        WatchedRepo::id,
        header = {
            item(key = "about") {
                Text(
                    "You get notifications for everything that happens in these repositories.",
                    Modifier.padding(16.dp),
                    style = PrimerTheme.typography.bodySmall,
                    color = PrimerTheme.colors.foreground.muted,
                )
                Divider()
            }
        },
        empty = { Blankslate("You don't watch any repositories", description = "Watch a repository to be notified about everything in it.", icon = Octicons.Eye24) },
    ) { repo ->
        ActionListItem(
            onClick = { navigator.navigate(Route.Repo(repo.repo)) },
            leading = { Avatar(repo.avatarUrl, null, size = 24.dp, square = true) },
            trailing = { SubscriptionMenu(repo) { model.setState(repo, it) } },
        ) {
            Text(repo.repo.name, style = PrimerTheme.typography.titleSmall, maxLines = 1)
            Text(repo.repo.owner, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted, maxLines = 1)
        }
    }
}

private enum class Subscription(val state: SubscriptionState, val title: String, val short: String, val description: String) {
    Participating(SubscriptionState.UNSUBSCRIBED, "Participating and @mentions", "Participating", "Only when you take part or are @mentioned"),
    All(SubscriptionState.SUBSCRIBED, "All activity", "All activity", "Everything that happens in the repository"),
    Ignore(SubscriptionState.IGNORED, "Ignore", "Ignored", "Never, not even when you are @mentioned"),
}

/** Watching only issues or releases is possible on the website, but not with GitHub's API. */
@Composable
private fun SubscriptionMenu(repo: WatchedRepo, onChange: (SubscriptionState) -> Unit) {
    val current = Subscription.entries.firstOrNull { it.state == repo.state } ?: Subscription.All
    val items = Subscription.entries.map { option ->
        MenuItem(option.title, description = option.description, selected = option == current, onClick = { onChange(option.state) })
    }
    ActionMenu(items) { open -> FilterChip(current.short, active = false, onClick = open) }
}
