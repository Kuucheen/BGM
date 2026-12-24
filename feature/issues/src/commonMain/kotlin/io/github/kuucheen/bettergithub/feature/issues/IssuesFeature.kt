package io.github.kuucheen.bettergithub.feature.issues

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelsModel
import io.github.kuucheen.bettergithub.feature.issues.labels.LabelsScreen
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestonesModel
import io.github.kuucheen.bettergithub.feature.issues.milestones.MilestonesScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Issues, labels and milestones. */
val issuesFeature = Feature(
    module = module {
        viewModel { parameters -> LabelsModel(parameters.get(), get()) }
        viewModel { parameters -> MilestonesModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Labels> { LabelsScreen(it.repo) }
        entry<Route.Milestones> { MilestonesScreen(it.repo) }
    },
)
