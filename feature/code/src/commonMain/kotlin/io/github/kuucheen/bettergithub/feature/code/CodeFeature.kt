package io.github.kuucheen.bettergithub.feature.code

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.code.blame.BlameModel
import io.github.kuucheen.bettergithub.feature.code.blame.BlameScreen
import io.github.kuucheen.bettergithub.feature.code.branches.BranchesModel
import io.github.kuucheen.bettergithub.feature.code.branches.BranchesScreen
import io.github.kuucheen.bettergithub.feature.code.commit.CommitModel
import io.github.kuucheen.bettergithub.feature.code.commit.CommitScreen
import io.github.kuucheen.bettergithub.feature.code.compare.CompareModel
import io.github.kuucheen.bettergithub.feature.code.compare.CompareScreen
import io.github.kuucheen.bettergithub.feature.code.edit.EditFileModel
import io.github.kuucheen.bettergithub.feature.code.edit.EditFileScreen
import io.github.kuucheen.bettergithub.feature.code.file.FileModel
import io.github.kuucheen.bettergithub.feature.code.file.FileScreen
import io.github.kuucheen.bettergithub.feature.code.find.FindFileModel
import io.github.kuucheen.bettergithub.feature.code.find.FindFileScreen
import io.github.kuucheen.bettergithub.feature.code.history.CommitsModel
import io.github.kuucheen.bettergithub.feature.code.history.CommitsScreen
import io.github.kuucheen.bettergithub.feature.code.push.PushModel
import io.github.kuucheen.bettergithub.feature.code.push.Pusher
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefPickerModel
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import io.github.kuucheen.bettergithub.feature.code.tree.TreeModel
import io.github.kuucheen.bettergithub.feature.code.tree.TreeScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Files, commits, branches and comparisons of a repository. */
val codeFeature = Feature(
    module = module {
        single { RepoChanges() }
        single { RefResolver(get()) }
        viewModel { parameters -> RefPickerModel(parameters.get(), get()) }
        viewModel { parameters -> TreeModel(parameters.get(), get(), get(), get()) }
        viewModel { parameters -> FileModel(parameters.get(), get(), get(), get(), get(), get()) }
        viewModel { parameters -> CommitsModel(parameters.get(), parameters.getOrNull(), get(), get()) }
        viewModel { parameters -> CommitModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> FindFileModel(parameters.get(), parameters.getOrNull(), get(), get()) }
        single { Pusher(get()) }
        viewModel { parameters -> PushModel(parameters.get(), parameters.getOrNull(), get(), get()) }
        viewModel { parameters -> EditFileModel(parameters.get(), get(), get(), get(), get()) }
        viewModel { parameters -> BlameModel(parameters.get(), get(), get()) }
        viewModel { parameters -> BranchesModel(parameters.get(), get()) }
        viewModel { parameters ->
            val route = parameters.get<Route.Compare>()
            CompareModel(route.repo, route.base, route.head, get())
        }
    },
    entries = {
        entry<Route.Tree> { TreeScreen(Location(it.repo, it.ref, it.path)) }
        entry<Route.File> { route ->
            val lines = route.firstLine?.let { it..(route.lastLine ?: it).coerceAtLeast(it) }
            FileScreen(Location(route.repo, route.ref, route.path), lines)
        }
        entry<Route.Blame> { BlameScreen(Location(it.repo, it.ref, it.path)) }
        entry<Route.EditFile> { EditFileScreen(it) }
        entry<Route.Commits> { CommitsScreen(Location(it.repo, it.ref, it.path.orEmpty()), it.author) }
        entry<Route.Commit> { CommitScreen(it.repo, it.sha) }
        entry<Route.FindFile> { FindFileScreen(it.repo, it.ref) }
        entry<Route.Branches> { BranchesScreen(it.repo) }
        entry<Route.Compare> { CompareScreen(it) }
    },
)
