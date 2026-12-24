package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Settings of the app and of the GitHub account. */
val settingsFeature = Feature(
    module = module {
        single { AppInfo(version = "") }
        viewModel { SettingsModel(get(), get(), get()) }
        viewModel { EditProfileModel(get()) }
        viewModel { EmailsModel(get()) }
        viewModel { KeysModel(get()) }
        viewModel { BlockedUsersModel(get()) }
        viewModel { SocialAccountsModel(get()) }
        viewModel { InvitationsModel(get()) }
        viewModel { SavedRepliesModel(get()) }
        viewModel { BillingModel(get()) }
    },
    entries = {
        entry<Route.Settings> { SettingsScreen() }
        entry<Route.Appearance> { AppearanceScreen() }
        entry<Route.About> { AboutScreen() }
        entry<Route.EditProfile> { EditProfileScreen() }
        entry<Route.Emails> { EmailsScreen() }
        entry<Route.Keys> { KeysScreen() }
        entry<Route.BlockedUsers> { BlockedUsersScreen() }
        entry<Route.SocialAccounts> { SocialAccountsScreen() }
        entry<Route.Invitations> { InvitationsScreen() }
        entry<Route.SavedReplies> { SavedRepliesScreen() }
        entry<Route.Billing> { BillingScreen() }
    },
)
