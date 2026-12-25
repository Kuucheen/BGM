package io.github.kuucheen.bettergithub.feature.insights

import io.github.kuucheen.bettergithub.feature.insights.advisories.AdvisoriesModel
import io.github.kuucheen.bettergithub.feature.insights.advisories.AdvisoryModel
import io.github.kuucheen.bettergithub.feature.insights.advisories.AdvisoryScreen
import io.github.kuucheen.bettergithub.feature.insights.advisories.ReportModel
import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertsModel
import io.github.kuucheen.bettergithub.feature.insights.graphs.CommitsModel
import io.github.kuucheen.bettergithub.feature.insights.graphs.ContributorsModel
import io.github.kuucheen.bettergithub.feature.insights.graphs.StarsModel
import io.github.kuucheen.bettergithub.feature.insights.project.CommunityModel
import io.github.kuucheen.bettergithub.feature.insights.project.DependenciesModel
import io.github.kuucheen.bettergithub.feature.insights.project.TrafficModel
import io.github.kuucheen.bettergithub.feature.insights.pulse.PulseModel
import io.github.kuucheen.bettergithub.feature.insights.security.PolicyModel
import io.github.kuucheen.bettergithub.feature.insights.security.SecurityModel
import io.github.kuucheen.bettergithub.feature.insights.security.SecurityScreen
import io.github.kuucheen.bettergithub.feature.insights.shared.MarkdownModel
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Statistics and security of a repository. */
val insightsFeature = Feature(
    module = module {
        viewModel { parameters -> InsightsModel(parameters.get(), get()) }
        viewModel { parameters -> PulseModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> ContributorsModel(parameters.get(), get()) }
        viewModel { parameters -> CommitsModel(parameters.get(), get()) }
        viewModel { parameters -> StarsModel(parameters.get(), get()) }
        viewModel { parameters -> CommunityModel(parameters.get(), get()) }
        viewModel { parameters -> DependenciesModel(parameters.get(), get()) }
        viewModel { parameters -> TrafficModel(parameters.get(), get()) }
        viewModel { parameters -> SecurityModel(parameters.get(), get()) }
        viewModel { parameters -> PolicyModel(parameters.get(), get()) }
        viewModel { parameters -> AlertsModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> AdvisoriesModel(parameters.get(), get()) }
        viewModel { parameters -> AdvisoryModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> ReportModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> MarkdownModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Insights> { InsightsScreen(it.repo, it.topic) }
        entry<Route.Security> { SecurityScreen(it.repo, it.page) }
        entry<Route.Advisory> { AdvisoryScreen(it.repo, it.ghsaId) }
    },
)
