package io.github.kuucheen.bettergithub.feature.social

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Who stars, watches and forks a repository. */
val socialFeature = Feature(
    module = module {
        viewModel { parameters -> PeopleModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> ForksModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Stargazers> { PeopleScreen(it.repo, PeopleKind.Stargazers) }
        entry<Route.Watchers> { PeopleScreen(it.repo, PeopleKind.Watchers) }
        entry<Route.Forks> { ForksScreen(it.repo) }
    },
)
