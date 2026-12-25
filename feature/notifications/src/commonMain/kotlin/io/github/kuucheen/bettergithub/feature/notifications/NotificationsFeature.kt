package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.notifications.background.AlertActions
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationCheck
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import io.github.kuucheen.bettergithub.feature.notifications.background.SeenThreads
import io.github.kuucheen.bettergithub.feature.notifications.inbox.InboxModel
import io.github.kuucheen.bettergithub.feature.notifications.inbox.InboxScreen
import io.github.kuucheen.bettergithub.feature.notifications.inbox.InboxStore
import io.github.kuucheen.bettergithub.feature.notifications.inbox.PollInterval
import io.github.kuucheen.bettergithub.feature.notifications.inbox.Triage
import io.github.kuucheen.bettergithub.feature.notifications.settings.NotificationSettingsModel
import io.github.kuucheen.bettergithub.feature.notifications.settings.NotificationSettingsScreen
import io.github.kuucheen.bettergithub.feature.notifications.settings.WatchingModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The inbox, and system notifications about what is new in it. */
val notificationsFeature = Feature(
    module = module {
        single { NotificationPreferences(get()) }
        single { SeenThreads(get()) }
        single { InboxStore(get()) }
        single { PollInterval(get()) }
        single { Triage(get(), get(), getOrNull(), CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
        factory { NotificationCheck(get(), get(), get()) }
        factory { AlertActions(get()) }
        viewModel {
            val accounts = get<AccountManager>()
            val seen = get<SeenThreads>()
            InboxModel(
                get(), get(), get(), get(), getOrNull(), get(),
                onSeen = { threads -> accounts.state.value.activeId?.let { seen.add(it, threads) } },
                settings = get(),
            )
        }
        viewModel { NotificationSettingsModel(get(), getOrNull(), get(), get()) }
        viewModel { WatchingModel(get()) }
    },
    entries = {
        entry<Route.Inbox> { InboxScreen() }
        entry<Route.NotificationSettings> { NotificationSettingsScreen() }
    },
)
