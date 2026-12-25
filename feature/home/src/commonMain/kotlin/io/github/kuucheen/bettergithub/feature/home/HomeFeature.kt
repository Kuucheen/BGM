package io.github.kuucheen.bettergithub.feature.home

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The start page: the user's work, favorites and activity feed. */
val homeFeature = Feature(
    module = module {
        single { HomeSettings(get()) }
        viewModel { HomeModel(get(), get(), get()) }
        viewModel { ActivityModel(get(), get(), get()) }
        viewModel { RepoFinderModel(get()) }
    },
    entries = {
        entry<Route.Home> { HomeScreen() }
    },
)
