package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.ActionsSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.AppsSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.AuditLogModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.BillingSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.BlockedUsersModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.CodeSecurityModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.CopilotSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgOptionsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.OrgSettingsScreen
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.SecretsSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.orgsettings.WebhooksSettingsModel
import io.github.kuucheen.bettergithub.feature.profile.overview.ProfileModel
import io.github.kuucheen.bettergithub.feature.profile.overview.ProfileScreen
import io.github.kuucheen.bettergithub.feature.profile.people.OrgPeopleModel
import io.github.kuucheen.bettergithub.feature.profile.people.OrgPeopleScreen
import io.github.kuucheen.bettergithub.feature.profile.people.PersonListKind
import io.github.kuucheen.bettergithub.feature.profile.people.PersonListModel
import io.github.kuucheen.bettergithub.feature.profile.people.PersonListScreen
import io.github.kuucheen.bettergithub.feature.profile.repos.ReposModel
import io.github.kuucheen.bettergithub.feature.profile.repos.ReposScreen
import io.github.kuucheen.bettergithub.feature.profile.sponsors.SponsorsModel
import io.github.kuucheen.bettergithub.feature.profile.sponsors.SponsorsScreen
import io.github.kuucheen.bettergithub.feature.profile.stars.RepoListsModel
import io.github.kuucheen.bettergithub.feature.profile.stars.StarListModel
import io.github.kuucheen.bettergithub.feature.profile.stars.StarListScreen
import io.github.kuucheen.bettergithub.feature.profile.stars.StarListsModel
import io.github.kuucheen.bettergithub.feature.profile.stars.StarredReposModel
import io.github.kuucheen.bettergithub.feature.profile.stars.StarsScreen
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamModel
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamScreen
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamsModel
import io.github.kuucheen.bettergithub.feature.profile.teams.TeamsScreen
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** People and organizations. */
val profileFeature = Feature(
    module = module {
        viewModel { (login: String?) -> ProfileModel(login, get()) }
        viewModel { parameters -> ReposModel(parameters.get(), get()) }
        viewModel { parameters -> StarredReposModel(parameters.get(), get()) }
        viewModel { parameters -> StarListsModel(parameters.get(), get()) }
        viewModel { parameters -> StarListModel(parameters.get(), get()) }
        viewModel { parameters -> RepoListsModel(parameters.get(), get()) }
        viewModel { parameters -> PersonListModel(parameters.get(), parameters.get(), get()) }
        viewModel { parameters -> SponsorsModel(parameters.get(), get()) }
        viewModel { parameters -> OrgPeopleModel(parameters.get(), get()) }
        viewModel { parameters -> TeamsModel(parameters.get(), get()) }
        viewModel { (org: String, slug: String) -> TeamModel(org, slug, get()) }
        viewModel { parameters -> OrgSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> OrgOptionsModel(parameters.get(), get()) }
        viewModel { parameters -> ActionsSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> AppsSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> AuditLogModel(parameters.get(), get()) }
        viewModel { parameters -> BillingSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> BlockedUsersModel(parameters.get(), get()) }
        viewModel { parameters -> CodeSecurityModel(parameters.get(), get()) }
        viewModel { parameters -> CopilotSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> SecretsSettingsModel(parameters.get(), get()) }
        viewModel { parameters -> WebhooksSettingsModel(parameters.get(), get()) }
    },
    entries = {
        entry<Route.Me> { ProfileScreen(login = null) }
        entry<Route.User> { ProfileScreen(it.login) }
        entry<Route.UserRepos> { ReposScreen(it.login) }
        entry<Route.UserStars> { StarsScreen(it.login) }
        entry<Route.StarList> { StarListScreen(it.login, it.listId, it.name) }
        entry<Route.Followers> { PersonListScreen(it.login, PersonListKind.Followers) }
        entry<Route.Following> { PersonListScreen(it.login, PersonListKind.Following) }
        entry<Route.Organizations> { PersonListScreen(it.login, PersonListKind.Organizations) }
        entry<Route.Sponsors> { SponsorsScreen(it.login) }
        entry<Route.OrgPeople> { OrgPeopleScreen(it.org) }
        entry<Route.OrgTeams> { TeamsScreen(it.org) }
        entry<Route.Team> { TeamScreen(it.org, it.slug) }
        entry<Route.OrgSettings> { OrgSettingsScreen(it.org, it.section) }
    },
)
