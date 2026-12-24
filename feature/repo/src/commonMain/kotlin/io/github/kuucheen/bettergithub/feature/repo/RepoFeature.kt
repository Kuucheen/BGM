package io.github.kuucheen.bettergithub.feature.repo

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.repo.activity.ActivityModel
import io.github.kuucheen.bettergithub.feature.repo.activity.ActivityScreen
import io.github.kuucheen.bettergithub.feature.repo.create.ForkModel
import io.github.kuucheen.bettergithub.feature.repo.create.ForkScreen
import io.github.kuucheen.bettergithub.feature.repo.create.NewRepoModel
import io.github.kuucheen.bettergithub.feature.repo.create.NewRepoScreen
import io.github.kuucheen.bettergithub.feature.repo.create.TemplateChoice
import io.github.kuucheen.bettergithub.feature.repo.overview.RefPickerModel
import io.github.kuucheen.bettergithub.feature.repo.overview.RepoModel
import io.github.kuucheen.bettergithub.feature.repo.overview.RepoScreen
import io.github.kuucheen.bettergithub.feature.repo.overview.StarListsModel
import io.github.kuucheen.bettergithub.feature.repo.people.ContributorsModel
import io.github.kuucheen.bettergithub.feature.repo.people.ContributorsScreen
import io.github.kuucheen.bettergithub.feature.repo.wiki.WikiModel
import io.github.kuucheen.bettergithub.feature.repo.wiki.WikiScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Overview, creation and forking of repositories. */
val repoFeature = Feature(
    module = module {
        single { TemplateChoice() }
        viewModel { parameters -> RepoModel(parameters.get(), get(), get(), get()) }
        viewModel { parameters -> RefPickerModel(parameters.get(), get()) }
        viewModel { parameters -> StarListsModel(parameters.get(), get()) }
        viewModel { NewRepoModel(get(), get()) }
        viewModel { parameters -> ForkModel(parameters.get(), get()) }
        viewModel { parameters -> ContributorsModel(parameters.get(), get()) }
        viewModel { parameters -> ActivityModel(parameters.get(), get()) }
        viewModel { parameters -> WikiModel(parameters[0], parameters[1], get()) }
    },
    entries = {
        entry<Route.Repo> { RepoScreen(it.repo) }
        entry<Route.NewRepo> { NewRepoScreen() }
        entry<Route.Fork> { ForkScreen(it.repo) }
        entry<Route.Contributors> { ContributorsScreen(it.repo) }
        entry<Route.Activity> { ActivityScreen(it.repo) }
        entry<Route.Wiki> { WikiScreen(it.repo, it.page) }
    },
)
