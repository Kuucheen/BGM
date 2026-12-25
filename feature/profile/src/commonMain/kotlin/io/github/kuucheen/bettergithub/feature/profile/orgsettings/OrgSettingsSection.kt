package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.Route

enum class OrgSettingsGroup(val title: String?) {
    General(null),
    Access("Access"),
    Automation("Code, planning, and automation"),
    Security("Security"),
    Integrations("Third-party access"),
    Archive("Archive"),
}

/**
 * The pages in the sidebar of an organization's settings that GitHub has an API for.
 * [path] is the last part of their address on github.com.
 */
enum class OrgSettingsSection(val path: String, val title: String, val icon: ImageVector, val group: OrgSettingsGroup) {
    General("profile", "General", Octicons.Gear16, OrgSettingsGroup.General),
    Billing("billing/summary", "Billing and usage", Octicons.CreditCard16, OrgSettingsGroup.Access),
    MemberPrivileges("member_privileges", "Member privileges", Octicons.People16, OrgSettingsGroup.Access),
    BlockedUsers("blocked_users", "Blocked users", Octicons.Blocked16, OrgSettingsGroup.Access),
    Repositories("repository-defaults", "Repository defaults", Octicons.Repo16, OrgSettingsGroup.Automation),
    Copilot("copilot/seat_management", "Copilot", Octicons.Copilot16, OrgSettingsGroup.Automation),
    Actions("actions", "Actions", Octicons.Play16, OrgSettingsGroup.Automation),
    Webhooks("hooks", "Webhooks", Octicons.Webhook16, OrgSettingsGroup.Automation),
    CodeSecurity("security_products", "Advanced Security", Octicons.Codescan16, OrgSettingsGroup.Security),
    Secrets("secrets/actions", "Secrets and variables", Octicons.KeyAsterisk16, OrgSettingsGroup.Security),
    Apps("installations", "GitHub Apps", Octicons.Apps16, OrgSettingsGroup.Integrations),
    AuditLog("audit-log", "Audit log", Octicons.Log16, OrgSettingsGroup.Archive),
    ;

    companion object {
        fun of(path: String?): OrgSettingsSection? = entries.firstOrNull { it.path == path }
    }
}

/** The address of a settings page on github.com. */
internal fun Navigator.settingsUrl(org: String, path: String): String =
    webUrl(Route.OrgSettings(org)).orEmpty().removeSuffix("/${OrgSettingsSection.General.path}") + "/$path"
