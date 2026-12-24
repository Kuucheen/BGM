package io.github.kuucheen.bettergithub.feature.repo

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.repo.create.TemplateChoice
import io.github.kuucheen.bettergithub.feature.repo.overview.RefPickerModel
import io.github.kuucheen.bettergithub.feature.repo.overview.RepoModel
import io.github.kuucheen.bettergithub.feature.repo.overview.RepoScreen
import io.github.kuucheen.bettergithub.feature.repo.overview.StarListsModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Overview, creation and forking of repositories. */
val repoFeature = Feature(
    module = module {
        single { TemplateChoice() }
        viewModel { parameters -> RepoModel(parameters.get(), get(), get(), get()) }
        viewModel { parameters -> RefPickerModel(parameters.get(), get()) }
        viewModel { parameters -> StarListsModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Repo> { RepoScreen(it.repo) }
    },
)
