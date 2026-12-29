package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.reposettings.access.AccessScreen
import io.github.kuucheen.bettergithub.feature.reposettings.access.ModerationScreen
import io.github.kuucheen.bettergithub.feature.reposettings.actions.ActionsScreen
import io.github.kuucheen.bettergithub.feature.reposettings.actions.RUNNERS
import io.github.kuucheen.bettergithub.feature.reposettings.actions.RunnersScreen
import io.github.kuucheen.bettergithub.feature.reposettings.branches.BranchesScreen
import io.github.kuucheen.bettergithub.feature.reposettings.branches.ProtectionRuleScreen
import io.github.kuucheen.bettergithub.feature.reposettings.environments.ENVIRONMENT_SECRETS
import io.github.kuucheen.bettergithub.feature.reposettings.environments.ENVIRONMENT_VARIABLES
import io.github.kuucheen.bettergithub.feature.reposettings.environments.EnvironmentScreen
import io.github.kuucheen.bettergithub.feature.reposettings.environments.EnvironmentsScreen
import io.github.kuucheen.bettergithub.feature.reposettings.general.GeneralScreen
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.DELIVERIES
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.DeliveriesScreen
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.DeliveryScreen
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.WebhookScreen
import io.github.kuucheen.bettergithub.feature.reposettings.hooks.WebhooksScreen
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.AutolinksScreen
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.CustomPropertiesScreen
import io.github.kuucheen.bettergithub.feature.reposettings.integrations.DeployKeysScreen
import io.github.kuucheen.bettergithub.feature.reposettings.pages.PagesScreen
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetScreen
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetTarget
import io.github.kuucheen.bettergithub.feature.reposettings.rules.RulesetsScreen
import io.github.kuucheen.bettergithub.feature.reposettings.rules.newRulesetTarget
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.EnvironmentSecretsScreen
import io.github.kuucheen.bettergithub.feature.reposettings.secrets.SecretsScreen
import io.github.kuucheen.bettergithub.feature.reposettings.security.CodeSecurityScreen
import io.ktor.http.decodeURLPart

/** The settings of a repository: the page at [path], such as `hooks/12`, or a list of all pages. */
@Composable
fun RepoSettingsScreen(repo: RepoId, path: String?) {
    val detail = path?.substringAfter('/', "")?.ifEmpty { null }
    when (path?.let { SettingsSection.of(it.substringBefore('/')) }) {
        null -> SettingsMenu(repo, path)
        SettingsSection.General -> GeneralScreen(repo)
        SettingsSection.Access -> AccessScreen(repo)
        SettingsSection.Branches ->
            if (detail == null) BranchesScreen(repo) else ProtectionRuleScreen(repo, detail.takeIf { it != SettingsSection.NEW })
        SettingsSection.Tags -> RulesetsScreen(repo, onlyTags = true)
        SettingsSection.Rules ->
            if (detail == null) RulesetsScreen(repo, onlyTags = false) else RulesetScreen(
                repo, detail.toLongOrNull(), newRulesetTarget(detail) ?: RulesetTarget.Branch,
            )
        SettingsSection.Actions -> if (detail == RUNNERS) RunnersScreen(repo) else ActionsScreen(repo)
        SettingsSection.Environments -> EnvironmentPage(repo, detail)
        SettingsSection.Secrets -> SecretsScreen(repo)
        SettingsSection.Moderation -> ModerationScreen(repo)
        SettingsSection.Webhooks -> WebhookPage(repo, detail)
        SettingsSection.Pages -> PagesScreen(repo)
        SettingsSection.Properties -> CustomPropertiesScreen(repo)
        SettingsSection.CodeSecurity -> CodeSecurityScreen(repo)
        SettingsSection.DeployKeys -> DeployKeysScreen(repo)
        SettingsSection.Autolinks -> AutolinksScreen(repo)
    }
}

@Composable
private fun WebhookPage(repo: RepoId, detail: String?) {
    if (detail == null) return WebhooksScreen(repo)
    val parts = detail.split('/')
    val hookId = parts.first().toLongOrNull()
    val deliveryId = parts.getOrNull(2)?.toLongOrNull()
    when {
        hookId != null && deliveryId != null -> DeliveryScreen(repo, hookId, deliveryId)
        hookId != null && parts.getOrNull(1) == DELIVERIES -> DeliveriesScreen(repo, hookId)
        else -> WebhookScreen(repo, hookId)
    }
}

@Composable
private fun EnvironmentPage(repo: RepoId, detail: String?) {
    if (detail == null) return EnvironmentsScreen(repo)
    val name = detail.substringBefore('/').decodeURLPart()
    when (detail.substringAfter('/', "")) {
        ENVIRONMENT_SECRETS -> EnvironmentSecretsScreen(repo, name, variables = false)
        ENVIRONMENT_VARIABLES -> EnvironmentSecretsScreen(repo, name, variables = true)
        else -> EnvironmentScreen(repo, name)
    }
}

@Composable
private fun SettingsMenu(repo: RepoId, path: String?) {
    val navigator = LocalNavigator.current
    val header = rememberRepoHeader(repo)
    Column {
        TopBar("Settings", subtitle = "$repo", onBack = { navigator.backFrom(Route.RepoSettings(repo, path)) })
        when {
            header == null -> SkeletonList(avatar = false)
            !header.canAdminister -> Blankslate(
                "Only for administrators",
                description = "Ask an administrator of $repo to change its settings. Its rulesets are open to everyone.",
                icon = Octicons.Lock24,
            ) { Button("View rulesets", { navigator.navigate(SettingsSection.Rules.route(repo)) }) }
            else -> Sections(repo)
        }
    }
}

@Composable
private fun Sections(repo: RepoId) {
    val navigator = LocalNavigator.current
    LazyColumn {
        SettingsSection.entries.groupBy { it.group }.forEach { (group, sections) ->
            if (group.title != null) item(key = group) { SectionHeader(group.title, Modifier.padding(top = 8.dp)) }
            items(sections, key = { it.path }) { section ->
                NavigationRow(section.title, section.icon, { navigator.navigate(section.route(repo)) })
                Divider()
            }
        }
        item(key = "website") {
            Column(Modifier.padding(top = 16.dp)) {
                WebsiteRow("GitHub Apps", repo, "installations", "Which apps can access this repository", Octicons.Hubot16)
                WebsiteRow("Email notifications", repo, "notifications", "Where to send an email about every push", Octicons.Mail16)
            }
        }
    }
}
