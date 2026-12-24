package io.github.kuucheen.bettergithub.feature.gists

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Lists of gists, a gist with its files, comments and history, and the editor. */
val gistsFeature = Feature(
    module = module {
        single { GistChanges() }
        viewModel { parameters -> GistsModel(parameters.getOrNull(), get(), get(), get()) }
        viewModel { parameters -> GistModel(parameters.get(), get(), get(), get()) }
        viewModel { parameters -> GistCommentsModel(parameters.get(), get(), get()) }
        viewModel { parameters -> EditGistModel(parameters.getOrNull(), get(), get(), get()) }
    },
    entries = {
        entry<Route.Gists> { GistsScreen(it.login) }
        entry<Route.Gist> { GistScreen(it.id) }
        entry<Route.EditGist> { EditGistScreen(it.id) }
    },
)
