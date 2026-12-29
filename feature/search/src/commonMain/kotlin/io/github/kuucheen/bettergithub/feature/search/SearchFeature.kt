package io.github.kuucheen.bettergithub.feature.search

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.search.explore.CollectionModel
import io.github.kuucheen.bettergithub.feature.search.explore.ExploreModel
import io.github.kuucheen.bettergithub.feature.search.explore.ExploreScreen
import io.github.kuucheen.bettergithub.feature.search.explore.TopicModel
import io.github.kuucheen.bettergithub.feature.search.explore.TopicScreen
import io.github.kuucheen.bettergithub.feature.search.explore.TrendingModel
import io.github.kuucheen.bettergithub.feature.search.explore.TrendingScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Search over all of GitHub, and finding something new without searching. */
val searchFeature = Feature(
    module = module {
        viewModel { parameters ->
            val route: Route.Search = parameters.get()
            SearchModel(if (route.startEditing) "" else route.query, route.type, get(), get())
        }
        viewModel { SuggestionsModel(get(), get()) }
        viewModel { ExploreModel(get()) }
        viewModel { parameters -> CollectionModel(parameters.get(), get()) }
        viewModel { TrendingModel(get()) }
        viewModel { parameters -> TopicModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Search> { SearchScreen(it) }
        entry<Route.Explore> { ExploreScreen() }
        entry<Route.Trending> { TrendingScreen() }
        entry<Route.Topic> { TopicScreen(it.name) }
    },
)
