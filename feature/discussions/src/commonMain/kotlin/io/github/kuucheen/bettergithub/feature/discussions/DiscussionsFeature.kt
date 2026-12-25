package io.github.kuucheen.bettergithub.feature.discussions

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.discussions.create.NewDiscussionModel
import io.github.kuucheen.bettergithub.feature.discussions.create.NewDiscussionScreen
import io.github.kuucheen.bettergithub.feature.discussions.detail.DiscussionModel
import io.github.kuucheen.bettergithub.feature.discussions.detail.DiscussionScreen
import io.github.kuucheen.bettergithub.feature.discussions.list.DiscussionListModel
import io.github.kuucheen.bettergithub.feature.discussions.list.DiscussionsScreen
import io.github.kuucheen.bettergithub.feature.discussions.list.MyDiscussionsScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Discussions. */
val discussionsFeature = Feature(
    module = module {
        viewModel { parameters -> DiscussionListModel(parameters.get(), get()) }
        viewModel { parameters -> DiscussionModel(parameters.get(), get(), get()) }
        viewModel { parameters -> NewDiscussionModel(parameters.get(), get(), get()) }
    },
    entries = {
        entry<Route.Discussions> { DiscussionsScreen(it.repo, it.category) }
        entry<Route.MyDiscussions> { MyDiscussionsScreen() }
        entry<Route.Discussion> { DiscussionScreen(it) }
        entry<Route.NewDiscussion> { NewDiscussionScreen(it) }
    },
)
