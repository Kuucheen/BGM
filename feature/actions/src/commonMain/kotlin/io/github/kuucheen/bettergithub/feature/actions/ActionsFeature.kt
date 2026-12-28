package io.github.kuucheen.bettergithub.feature.actions

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.actions.caches.CachesModel
import io.github.kuucheen.bettergithub.feature.actions.caches.CachesScreen
import io.github.kuucheen.bettergithub.feature.actions.details.RunModel
import io.github.kuucheen.bettergithub.feature.actions.details.RunScreen
import io.github.kuucheen.bettergithub.feature.actions.dispatch.DispatchModel
import io.github.kuucheen.bettergithub.feature.actions.job.JobModel
import io.github.kuucheen.bettergithub.feature.actions.job.JobScreen
import io.github.kuucheen.bettergithub.feature.actions.runners.RunnersModel
import io.github.kuucheen.bettergithub.feature.actions.runners.RunnersScreen
import io.github.kuucheen.bettergithub.feature.actions.runs.ActionsModel
import io.github.kuucheen.bettergithub.feature.actions.runs.ActionsScreen
import io.github.kuucheen.bettergithub.feature.actions.shared.RunRestarts
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Workflows, runs, jobs and logs. */
val actionsFeature = Feature(
    module = module {
        single { RunRestarts() }
        viewModel { parameters -> ActionsModel(parameters[0], parameters.getOrNull(), get()) }
        viewModel { parameters -> DispatchModel(parameters[0], parameters[1], parameters[2], get()) }
        viewModel { parameters -> RunModel(parameters[0], parameters[1], parameters.getOrNull(), get(), get(), get()) }
        viewModel { parameters -> JobModel(parameters[0], parameters[1], parameters[2], get(), get(), get(), get()) }
        viewModel { parameters -> CachesModel(parameters[0], get()) }
        viewModel { parameters -> RunnersModel(parameters[0], get()) }
    },
    entries = {
        entry<Route.Actions> { ActionsScreen(it.repo, it.workflowId) }
        entry<Route.WorkflowRun> { RunScreen(it.repo, it.runId, it.attempt) }
        entry<Route.Job> { JobScreen(it.repo, it.runId, it.jobId) }
        entry<Route.ActionsCaches> { CachesScreen(it.repo) }
        entry<Route.ActionsRunners> { RunnersScreen(it.repo) }
    },
)
