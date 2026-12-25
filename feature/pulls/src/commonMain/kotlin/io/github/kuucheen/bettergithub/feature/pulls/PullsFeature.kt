package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.pulls.checks.ChecksModel
import io.github.kuucheen.bettergithub.feature.pulls.commits.CommitsModel
import io.github.kuucheen.bettergithub.feature.pulls.create.NewPullModel
import io.github.kuucheen.bettergithub.feature.pulls.create.NewPullScreen
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullModel
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullScreen
import io.github.kuucheen.bettergithub.feature.pulls.files.FilesModel
import io.github.kuucheen.bettergithub.feature.pulls.list.MyPullsScreen
import io.github.kuucheen.bettergithub.feature.pulls.list.PullListModel
import io.github.kuucheen.bettergithub.feature.pulls.list.PullsScreen
import io.github.kuucheen.bettergithub.feature.pulls.merge.MergeModel
import io.github.kuucheen.bettergithub.feature.pulls.review.ReviewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Pull requests and reviews. */
val pullsFeature = Feature(
    module = module {
        viewModel { parameters -> PullListModel(parameters[0], parameters[1], get()) }
        viewModel { parameters -> PullModel(parameters[0], parameters[1], get(), get()) }
        viewModel { parameters -> ReviewModel(parameters[0], parameters[1], get(), get()) }
        viewModel { parameters -> MergeModel(parameters[0], parameters[1], get()) }
        viewModel { parameters -> ChecksModel(parameters[0], parameters[1], get()) }
        viewModel { parameters -> CommitsModel(parameters[0], parameters[1], get()) }
        viewModel { parameters -> FilesModel(parameters[0], parameters[1], get(), get()) }
        viewModel { parameters -> NewPullModel(parameters.get(), get(), get()) }
    },
    entries = {
        entry<Route.Pulls> { PullsScreen(it.repo, it.query) }
        entry<Route.MyPulls> { MyPullsScreen(it.filter) }
        entry<Route.Pull> { PullScreen(it) }
        entry<Route.NewPull> { NewPullScreen(it) }
    },
)
