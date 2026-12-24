package io.github.kuucheen.bettergithub.feature.reposettings

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.reposettings.general.GeneralModel
import io.github.kuucheen.bettergithub.feature.reposettings.general.GeneralScreen
import io.github.kuucheen.bettergithub.feature.reposettings.general.TopicSearchModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Administration of a repository. */
val reposettingsFeature = Feature(
    module = module {
        viewModel { BranchSearchModel(it.get(), get()) }
        viewModel { GeneralModel(it.get(), get()) }
        viewModel { TopicSearchModel(get()) }
    },
    entries = {
        entry<Route.RepoSettings> { GeneralScreen(it.repo) }
    },
)
