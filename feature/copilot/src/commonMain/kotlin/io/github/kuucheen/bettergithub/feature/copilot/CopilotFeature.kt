package io.github.kuucheen.bettergithub.feature.copilot

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.copilot.automations.AutomationsModel
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.CodespacesModel
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.CodespacesScreen
import io.github.kuucheen.bettergithub.feature.copilot.codespaces.NewCodespaceModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.BranchPickerModel
import io.github.kuucheen.bettergithub.feature.copilot.shared.RepositoryPickerModel
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpaceModel
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpaceScreen
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpacesModel
import io.github.kuucheen.bettergithub.feature.copilot.spaces.SpacesScreen
import io.github.kuucheen.bettergithub.feature.copilot.tasks.AgentTaskModel
import io.github.kuucheen.bettergithub.feature.copilot.tasks.AgentTaskScreen
import io.github.kuucheen.bettergithub.feature.copilot.tasks.AgentTasksModel
import io.github.kuucheen.bettergithub.feature.copilot.tasks.AgentTasksScreen
import io.github.kuucheen.bettergithub.feature.copilot.tasks.NewTaskModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Copilot agent tasks, Spaces and codespaces. */
val copilotFeature = Feature(
    module = module {
        viewModel { parameters -> AgentTasksModel(parameters.getOrNull<RepoId>(), get(), get()) }
        viewModel { parameters -> AgentTaskModel(parameters.getOrNull<RepoId>(), parameters.get<String>(), get()) }
        viewModel { parameters -> NewTaskModel(parameters.get(), get(), get()) }
        viewModel { parameters -> AutomationsModel(parameters.getOrNull<RepoId>(), get()) }
        viewModel { CodespacesModel(get()) }
        viewModel { NewCodespaceModel(get()) }
        viewModel { parameters -> SpacesModel(parameters.get(), get(), get()) }
        viewModel { parameters -> SpaceModel(parameters.get(), get()) }
        viewModel { RepositoryPickerModel(get()) }
        viewModel { parameters -> BranchPickerModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.AgentTasks> { AgentTasksScreen(it.repo) }
        entry<Route.AgentTask> { AgentTaskScreen(it.repo, it.taskId) }
        entry<Route.CopilotSpaces> { SpacesScreen(it) }
        entry<Route.CopilotSpace> { SpaceScreen(it) }
        entry<Route.Codespaces> { CodespacesScreen() }
    },
)
