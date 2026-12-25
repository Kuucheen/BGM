package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.graphql.OrganizationAccessQuery
import io.github.kuucheen.bettergithub.feature.profile.people.OrgAccess
import io.github.kuucheen.bettergithub.feature.profile.people.toAccess
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

class OrgSettingsModel(org: String, github: GitHubClient) : ScreenModel() {
    val access: Loader<OrgAccess> = loader { github.cachedQuery(OrganizationAccessQuery(org)).map { Cached(it.value.toAccess(), it.isFresh) } }
}

/** The settings of an organization: the page at [path], or a list of all pages. */
@Composable
fun OrgSettingsScreen(org: String, path: String?) = when (OrgSettingsSection.of(path)) {
    null -> SettingsMenu(org)
    OrgSettingsSection.General -> GeneralSettings(org)
    OrgSettingsSection.Billing -> BillingSettings(org)
    OrgSettingsSection.MemberPrivileges -> MemberPrivileges(org)
    OrgSettingsSection.BlockedUsers -> BlockedUsersSettings(org)
    OrgSettingsSection.Repositories -> RepositoryDefaults(org)
    OrgSettingsSection.Copilot -> CopilotSettings(org)
    OrgSettingsSection.Actions -> ActionsSettings(org)
    OrgSettingsSection.Webhooks -> WebhooksSettings(org)
    OrgSettingsSection.CodeSecurity -> CodeSecuritySettings(org)
    OrgSettingsSection.Secrets -> SecretsSettings(org)
    OrgSettingsSection.Apps -> AppsSettings(org)
    OrgSettingsSection.AuditLog -> AuditLogSettings(org)
}

@Composable
private fun SettingsMenu(org: String, model: OrgSettingsModel = koinViewModel { parametersOf(org) }) {
    val navigator = LocalNavigator.current
    Column {
        TopBar("Settings", subtitle = org, onBack = navigator::back)
        LoadContent(model.access) { access ->
            LazyColumn {
                if (!access.isOwner) {
                    item { Blankslate("Only for owners", description = "Ask an owner of $org to change its settings.", icon = Octicons.Lock24) }
                    return@LazyColumn
                }
                OrgSettingsSection.entries.groupBy { it.group }.forEach { (group, sections) ->
                    if (group.title != null) item(key = group) { SectionHeader(group.title, Modifier.padding(top = 8.dp)) }
                    items(sections, key = { it.path }) { section ->
                        NavigationRow(section.title, section.icon, { navigator.navigate(Route.OrgSettings(org, section.path)) })
                        Divider()
                    }
                }
                item(key = "website") { AllSettings(org) }
            }
        }
    }
}

@Composable
private fun AllSettings(org: String) {
    val navigator = LocalNavigator.current
    ActionListItem(
        "All settings on the web",
        Modifier.padding(top = 16.dp),
        description = "Roles, rulesets, authentication, tokens and others that GitHub has no API for",
        icon = Octicons.Globe16,
        onClick = { navigator.openInBrowser(navigator.settingsUrl(org, OrgSettingsSection.General.path)) },
        trailing = { Octicon(Octicons.LinkExternal16, null, tint = PrimerTheme.colors.foreground.muted) },
    )
}
