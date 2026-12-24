package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Signing in and switching accounts. */
val authFeature = Feature(
    module = module {
        single { OAuthConfig(clientId = "") }
        single { ServerLookup(get()) }
        single { DeviceFlow(get()) }
        single { TokenCheck(get(), get()) }
        viewModel { SignInModel(get(), get(), get(), get(), get()) }
        viewModel { AccountsModel(get(), get()) }
    },
    entries = {
        entry<Route.SignIn> { SignInScreen(it.addAccount) }
        entry<Route.Accounts> { AccountsScreen() }
    },
)
