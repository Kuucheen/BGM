package io.github.kuucheen.bettergithub.feature.projects

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.projects.list.OwnerProjectsScreen
import io.github.kuucheen.bettergithub.feature.projects.list.ProjectListModel
import io.github.kuucheen.bettergithub.feature.projects.list.RepoProjectsScreen
import io.github.kuucheen.bettergithub.feature.projects.project.ArrangementStore
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectModel
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectScreen
import io.github.kuucheen.bettergithub.feature.projects.settings.ArchiveModel
import io.github.kuucheen.bettergithub.feature.projects.settings.StatusUpdatesModel
import io.github.kuucheen.bettergithub.feature.projects.settings.WorkflowsModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Lists of projects, and projects as boards, tables and roadmaps. */
val projectsFeature = Feature(
    module = module {
        single { ArrangementStore(get()) }
        viewModel { parameters -> ProjectListModel(parameters.get(), get()) }
        viewModel { parameters -> ProjectModel(parameters.get(), get(), get()) }
        viewModel { parameters -> StatusUpdatesModel(parameters.get(), get()) }
        viewModel { parameters -> ArchiveModel(parameters.get(), get()) }
        viewModel { parameters -> WorkflowsModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.RepoProjects> { RepoProjectsScreen(it.repo) }
        entry<Route.UserProjects> { OwnerProjectsScreen(it.login) }
        entry<Route.Project> { ProjectScreen(it) }
    },
)
