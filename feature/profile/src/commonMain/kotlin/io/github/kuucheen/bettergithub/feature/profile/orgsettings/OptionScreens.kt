package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A setting that is on or off. [key] is its name in the REST API. */
private class OrgSwitch(val key: String, val title: String, val description: String? = null)

private class ProfileField(
    val key: String,
    val label: String,
    val hint: String? = null,
    val keyboard: KeyboardType = KeyboardType.Text,
    val lines: Int = 1,
)

private val profileFields = listOf(
    ProfileField("name", "Organization display name"),
    ProfileField("description", "Description", lines = 2),
    ProfileField("email", "Email", "Everybody can see it", KeyboardType.Email),
    ProfileField("blog", "URL", keyboard = KeyboardType.Uri),
    ProfileField("location", "Location"),
    ProfileField("company", "Company"),
    ProfileField("twitter_username", "X username"),
    ProfileField("billing_email", "Billing email", "Only owners can see it", KeyboardType.Email),
)

private val basePermissions = listOf(
    Choice("none", "No permission", "Members can only clone and pull public repositories."),
    Choice("read", "Read", "Members can clone and pull all repositories."),
    Choice("write", "Write", "Members can clone, pull, and push all repositories."),
    Choice("admin", "Admin", "Members can clone, pull, push, and add new collaborators to all repositories."),
)

private val creationSwitches = listOf(
    OrgSwitch("members_can_create_public_repositories", "Public", "Members can create repositories that anyone can see."),
    OrgSwitch("members_can_create_private_repositories", "Private", "Members can create repositories for people with permission."),
)

private val internalSwitch =
    OrgSwitch("members_can_create_internal_repositories", "Internal", "Members can create repositories that all members of the enterprise can see.")

private val forkingSwitches = listOf(
    OrgSwitch(
        "members_can_fork_private_repositories",
        "Allow forking of private repositories",
        "Public repositories can always be forked. Each repository can also have its own setting.",
    ),
)

private val pagesSwitches = listOf(
    OrgSwitch("members_can_create_public_pages", "Public", "Members can publish sites that anyone can see."),
    OrgSwitch("members_can_create_private_pages", "Private", "Members can publish sites for people with access to the repository."),
)

/** What the REST API tells but doesn't let anybody change. */
private val websiteSwitches = listOf(
    OrgSwitch("members_can_change_repo_visibility", "Change repository visibility"),
    OrgSwitch("members_can_delete_repositories", "Delete or transfer repositories"),
    OrgSwitch("members_can_delete_issues", "Delete issues"),
    OrgSwitch("members_can_invite_outside_collaborators", "Invite outside collaborators"),
    OrgSwitch("members_can_create_teams", "Create teams"),
    OrgSwitch("members_can_view_dependency_insights", "View dependency insights"),
    OrgSwitch("readers_can_create_discussions", "Create discussions with read access"),
)

private val repositorySwitches = listOf(
    OrgSwitch(
        "web_commit_signoff_required",
        "Require sign off on web-based commits",
        "Contributors agree to the terms of a repository when they commit on the website.",
    ),
    OrgSwitch("deploy_keys_enabled_for_repositories", "Deploy keys", "SSH keys that give access to a single repository can be added."),
    OrgSwitch("has_organization_projects", "Projects of the organization"),
    OrgSwitch("has_repository_projects", "Projects of its repositories"),
)

/** Loads the options and shows [content] to owners; others don't get to know them. */
@Composable
private fun OptionsPage(org: String, section: OrgSettingsSection, model: OrgOptionsModel, content: @Composable (OrgOptions) -> Unit) {
    OrgSettingsPage(org, section, model) {
        LoadContent(model.options, placeholder = { CardsPlaceholder() }) { options ->
            if (options.isOwner) {
                content(options)
            } else {
                NotAvailable(org, section, "Only for owners", "GitHub shows this to owners of $org whose token has the scope \"admin:org\".")
            }
        }
    }
}

@Composable
internal fun GeneralSettings(org: String, model: OrgOptionsModel = koinViewModel { parametersOf(org) }) =
    OptionsPage(org, OrgSettingsSection.General, model) { options ->
        var edited by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
        val changes = edited.filter { (key, text) -> text.trim() != options.text(key) }
        Column {
            SettingsColumn(Modifier.weight(1f)) {
                profileFields.forEach { field ->
                    FormField(field.label, hint = field.hint) {
                        TextInput(
                            edited[field.key] ?: options.text(field.key),
                            { edited = edited + (field.key to it) },
                            minLines = field.lines,
                            keyboardType = field.keyboard,
                        )
                    }
                }
                SettingsCard("More on the web") {
                    WebsiteRow("Profile picture and social accounts", org, OrgSettingsSection.General.path)
                    Divider()
                    WebsiteRow("Rename, archive or delete $org", org, OrgSettingsSection.General.path)
                }
            }
            Divider(color = PrimerTheme.colors.border.default)
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Button("Update profile", { model.saveTexts(changes) }, Modifier.fillMaxWidth(), ButtonVariant.Primary, enabled = changes.isNotEmpty())
            }
        }
    }

@Composable
internal fun MemberPrivileges(org: String, model: OrgOptionsModel = koinViewModel { parametersOf(org) }) =
    OptionsPage(org, OrgSettingsSection.MemberPrivileges, model) { options ->
        var chosen by remember { mutableStateOf<Choice?>(null) }
        SettingsColumn {
            SettingsCard("Base permissions", "What every member may do in all repositories, unless they have a higher role in one.") {
                val current = options.text(OrgOptions.BASE_PERMISSION)
                ChoiceRow("Permission", basePermissions, current) { if (it.value != current) chosen = it }
            }
            val creation = if (options.isOn(internalSwitch.key) == true) creationSwitches + internalSwitch else creationSwitches
            SwitchCard("Repository creation", creation, options, model)
            SwitchCard("Repository forking", forkingSwitches, options, model)
            SwitchCard("Pages creation", pagesSwitches, options, model)
            val readOnly = websiteSwitches.filter { options.isOn(it.key) != null }
            if (readOnly.isNotEmpty()) {
                SettingsCard("Members can also", readOnly, "This can only be changed on the web.") {
                    ValueRow(it.title, if (options.isOn(it.key) == true) "Yes" else "No")
                }
            }
        }
        chosen?.let { permission ->
            ConfirmDialog(
                title = "Change base permission to “${permission.title}”?",
                text = "${permission.description} This affects everyone in $org at once.",
                confirmText = "Change permission",
                onConfirm = { model.change(OrgOptions.BASE_PERMISSION, permission.value) },
                onDismiss = { chosen = null },
            )
        }
    }

@Composable
internal fun RepositoryDefaults(org: String, model: OrgOptionsModel = koinViewModel { parametersOf(org) }) =
    OptionsPage(org, OrgSettingsSection.Repositories, model) { options ->
        SettingsColumn {
            SwitchCard("All repositories", repositorySwitches, options, model)
            SettingsCard("New repositories") {
                val branch = options.text("default_repository_branch")
                if (branch.isNotEmpty()) {
                    ValueRow("Default branch", branch)
                    Divider()
                }
                WebsiteRow("Change default branch and labels", org, OrgSettingsSection.Repositories.path)
            }
        }
    }

@Composable
private fun SwitchCard(title: String, switches: List<OrgSwitch>, options: OrgOptions, model: OrgOptionsModel) {
    val known = switches.filter { options.isOn(it.key) != null }
    if (known.isEmpty()) return
    SettingsCard(title, known) {
        SwitchRow(it.title, options.isOn(it.key) == true, { on -> model.change(it.key, on) }, description = it.description)
    }
}
