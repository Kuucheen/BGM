package io.github.kuucheen.bettergithub.feature.reposettings

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route

enum class SettingsGroup(val title: String?) {
    General(null),
    Access("Access"),
    Automation("Code and automation"),
    Security("Security"),
    Integrations("Integrations"),
}

/** The pages in the sidebar of a repository's settings on github.com. [path] is the last part of their address there. */
enum class SettingsSection(val path: String, val title: String, val icon: ImageVector, val group: SettingsGroup) {
    General("general", "General", Octicons.Gear16, SettingsGroup.General),
    Access("access", "Collaborators and teams", Octicons.People16, SettingsGroup.Access),
    Moderation("interaction_limits", "Moderation options", Octicons.CommentDiscussion16, SettingsGroup.Access),
    Branches("branches", "Branches", Octicons.GitBranch16, SettingsGroup.Automation),
    Tags("tag_protection", "Tags", Octicons.Tag16, SettingsGroup.Automation),
    Rules("rules", "Rulesets", Octicons.RepoPush16, SettingsGroup.Automation),
    Actions("actions", "Actions", Octicons.Play16, SettingsGroup.Automation),
    Webhooks("hooks", "Webhooks", Octicons.Webhook16, SettingsGroup.Automation),
    Environments("environments", "Environments", Octicons.Server16, SettingsGroup.Automation),
    Pages("pages", "Pages", Octicons.Browser16, SettingsGroup.Automation),
    Properties("custom-properties", "Custom properties", Octicons.Note16, SettingsGroup.Automation),
    CodeSecurity("security_analysis", "Advanced Security", Octicons.Codescan16, SettingsGroup.Security),
    DeployKeys("keys", "Deploy keys", Octicons.Key16, SettingsGroup.Security),
    Secrets("secrets", "Secrets and variables", Octicons.KeyAsterisk16, SettingsGroup.Security),
    Autolinks("key_links", "Autolink references", Octicons.CrossReference16, SettingsGroup.Integrations),
    ;

    /** [detail] names one entry of the section, such as the id of a webhook. */
    fun route(repo: RepoId, detail: String? = null) = Route.RepoSettings(repo, if (detail == null) path else "$path/$detail")

    companion object {
        /** The detail of a page that creates something. */
        const val NEW = "new"

        fun of(path: String): SettingsSection? = entries.firstOrNull { it.path == path }
    }
}

/** The address of a settings page on github.com, such as `installations`. */
internal fun Navigator.settingsUrl(repo: RepoId, path: String = ""): String =
    webUrl(Route.RepoSettings(repo)).orEmpty() + if (path.isEmpty()) "" else "/$path"
