package io.github.kuucheen.bettergithub.feature.releases

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.releases.deployments.DeploymentsModel
import io.github.kuucheen.bettergithub.feature.releases.deployments.DeploymentsScreen
import io.github.kuucheen.bettergithub.feature.releases.edit.EditReleaseModel
import io.github.kuucheen.bettergithub.feature.releases.edit.EditReleaseScreen
import io.github.kuucheen.bettergithub.feature.releases.packages.PackageModel
import io.github.kuucheen.bettergithub.feature.releases.packages.PackageScreen
import io.github.kuucheen.bettergithub.feature.releases.packages.PackagesModel
import io.github.kuucheen.bettergithub.feature.releases.packages.PackagesScreen
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleaseModel
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleaseScreen
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleasesModel
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleasesScreen
import io.github.kuucheen.bettergithub.feature.releases.tags.TagsModel
import io.github.kuucheen.bettergithub.feature.releases.tags.TagsScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Releases, tags, packages and deployments. */
val releasesFeature = Feature(
    module = module {
        single { ReleaseChanges() }
        viewModel { parameters -> ReleasesModel(parameters.get(), get(), get()) }
        viewModel { parameters -> ReleaseModel(parameters[0], parameters[1], get(), get(), get()) }
        viewModel { parameters -> EditReleaseModel(parameters[0], parameters[1], get(), get()) }
        viewModel { parameters -> TagsModel(parameters.get(), get(), get(), get()) }
        viewModel { parameters -> PackagesModel(parameters[0], parameters[1], get(), get()) }
        viewModel { parameters -> PackageModel(parameters[0], parameters[1], parameters[2], get(), get(), get()) }
        viewModel { parameters -> DeploymentsModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Releases> { ReleasesScreen(it.repo) }
        entry<Route.Release> { ReleaseScreen(it.repo, it.tag) }
        entry<Route.EditRelease> { EditReleaseScreen(it.repo, it.tag) }
        entry<Route.Tags> { TagsScreen(it.repo) }
        entry<Route.Packages> { PackagesScreen(it.login, it.repo) }
        entry<Route.Package> { PackageScreen(it.login, it.type, it.name) }
        entry<Route.Deployments> { DeploymentsScreen(it.repo) }
    },
)
