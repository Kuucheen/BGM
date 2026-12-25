package io.github.kuucheen.bettergithub.feature.reposettings

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.Feature
import io.github.kuucheen.bettergithub.feature.reposettings.access.AccessModel
import io.github.kuucheen.bettergithub.feature.reposettings.access.ModerationModel
import io.github.kuucheen.bettergithub.feature.reposettings.actions.ActionsModel
import io.github.kuucheen.bettergithub.feature.reposettings.actions.RunnersModel
import io.github.kuucheen.bettergithub.feature.reposettings.branches.BranchesModel
import io.github.kuucheen.bettergithub.feature.reposettings.branches.ProtectionRuleModel
import io.github.kuucheen.bettergithub.feature.reposettings.branches.RepositoryKindModel
import io.github.kuucheen.bettergithub.feature.reposettings.branches.RequirementsModel
import io.github.kuucheen.bettergithub.feature.reposettings.environments.EnvironmentModel
import io.github.kuucheen.bettergithub.feature.reposettings.environments.EnvironmentsModel
import io.github.kuucheen.bettergithub.feature.reposettings.general.GeneralModel
import io.github.kuucheen.bettergithub.feature.reposettings.general.TopicSearchModel
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.DeliveriesModel
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.DeliveryModel
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.WebhookModel
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.WebhooksModel
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.AutolinksModel
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.CustomPropertiesModel
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.DeployKeysModel
import io.github.kuucheen.bettergithub.feature.reposettings.pages.PagesModel
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetModel
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetTarget
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetsModel
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.SecretsModel
import io.github.kuucheen.bettergithub.feature.reposettings.security.CodeSecurityModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Administration of a repository. */
val reposettingsFeature = Feature(
    module = module {
        viewModel { BranchSearchModel(it.get(), get()) }
        viewModel { GeneralModel(it.get(), get()) }
        viewModel { TopicSearchModel(get()) }
        viewModel { AccessModel(it.get(), get()) }
        viewModel { ActorSearchModel(it.get(), it.get(), get()) }
        viewModel { BranchesModel(it.get(), get()) }
        viewModel { ProtectionRuleModel(it.get(), it.getOrNull(), get()) }
        viewModel { RequirementsModel(it.get(), get()) }
        viewModel { RepositoryKindModel(it.get(), get()) }
        viewModel { RulesetsModel(it.get(), get()) }
        viewModel { (repo: RepoId, id: Long?, target: RulesetTarget) -> RulesetModel(repo, id, target, get()) }
        viewModel { ActionsModel(it.get(), get()) }
        viewModel { RunnersModel(it.get(), get()) }
        viewModel { SecretsModel(it.get(), it.get(), get()) }
        viewModel { EnvironmentsModel(it.get(), get()) }
        viewModel { EnvironmentModel(it.get(), it.get(), get()) }
        viewModel { WebhooksModel(it.get(), get()) }
        viewModel { WebhookModel(it.get(), it.getOrNull(), get()) }
        viewModel { DeliveriesModel(it.get(), it.get(), get()) }
        viewModel { (repo: RepoId, hookId: Long, id: Long) -> DeliveryModel(repo, hookId, id, get()) }
        viewModel { PagesModel(it.get(), get()) }
        viewModel { DeployKeysModel(it.get(), get()) }
        viewModel { AutolinksModel(it.get(), get()) }
        viewModel { CustomPropertiesModel(it.get(), get()) }
        viewModel { CodeSecurityModel(it.get(), get()) }
        viewModel { ModerationModel(it.get(), get()) }
    },
    entries = {
        entry<Route.RepoSettings> { RepoSettingsScreen(it.repo, it.section) }
    },
)
