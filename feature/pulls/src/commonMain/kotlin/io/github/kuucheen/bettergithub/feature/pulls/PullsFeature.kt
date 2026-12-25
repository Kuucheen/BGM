package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.pulls.list.MyPullsScreen
import io.github.kuucheen.bettergithub.feature.pulls.list.PullListModel
import io.github.kuucheen.bettergithub.feature.pulls.list.PullsScreen
import io.ktor.http.parameters
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Pull requests and reviews. */
val pullsFeature = Feature(
    module = module {
        viewModel { parameters -> PullListModel(parameters[0], parameters[1], get()) }
    },
    entries = {
        entry<Route.Pulls> { PullsScreen(it.repo, it.query) }
        entry<Route.MyPulls> { MyPullsScreen(it.filter) }
    },
)
