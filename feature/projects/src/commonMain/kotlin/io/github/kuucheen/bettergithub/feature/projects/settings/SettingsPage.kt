package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2Roles
import io.github.kuucheen.bettergithub.feature.projects.api.toPerson
import io.github.kuucheen.bettergithub.feature.projects.graphql.FindTeamsQuery
import io.github.kuucheen.bettergithub.feature.projects.item.PeoplePicker
import io.github.kuucheen.bettergithub.feature.projects.item.TextDialog
import io.github.kuucheen.bettergithub.feature.projects.model.Person
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectAdmin
import io.github.kuucheen.bettergithub.feature.projects.project.ProjectModel
import io.github.kuucheen.bettergithub.feature.projects.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.projects.shared.rememberSearch

@Composable
internal fun SettingsPage(project: Project, model: ProjectModel, onFields: () -> Unit, onClose: () -> Unit) {
    val summary = project.summary
    val admin = model.admin
    val navigator = LocalNavigator.current
    val running by model.running.collectAsStateWithLifecycle()
    var publishing by remember { mutableStateOf(false) }
    if (publishing) {
        ConfirmDialog(
            "Make this project public?",
            "Everyone on the internet will be able to see it. Issues and pull requests of private repositories stay hidden.",
            "Make public",
            { admin.setPublic(true) },
            { publishing = false },
        )
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", subtitle = summary.title, onBack = onClose)
        Column(Modifier.fillMaxWidth().weight(1f).imePadding().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            Details(project, ProjectAdmin.KEY in running, admin)
            Divider()
            NavigationRow("Fields", Octicons.Rows16, onFields, count = project.fields.count { it.isCustom })
            Divider()
            Repositories(project, admin)
            Divider()
            Access(project, admin)
            Divider()
            SwitchRow(
                "Public",
                summary.isPublic,
                { if (it) publishing = true else admin.setPublic(false) },
                description = "${if (summary.isPublic) "Everyone on the internet" else "Only people with access"} can see this project.",
                icon = if (summary.isPublic) Octicons.Globe16 else Octicons.Lock16,
            )
            if (summary.owner.isOrg) {
                SwitchRow(
                    "Template",
                    summary.isTemplate,
                    admin::setTemplate,
                    description = "Others can start projects from this one.",
                    icon = Octicons.ProjectTemplate16,
                )
            }
            Divider()
            DangerZone(project, admin)
            ActionListItem(
                "More settings on github.com",
                icon = Octicons.LinkExternal16,
                onClick = { navigator.openInBrowser("${summary.url}/settings") },
            )
        }
    }
}

@Composable
private fun Details(project: Project, saving: Boolean, admin: ProjectAdmin) {
    val summary = project.summary
    val toaster = LocalToaster.current
    var title by rememberSaveable { mutableStateOf(summary.title) }
    var description by rememberSaveable { mutableStateOf(summary.description.orEmpty()) }
    var readme by rememberSaveable { mutableStateOf(project.readme) }
    val isChanged = title.trim() != summary.title || description.trim() != summary.description.orEmpty() || readme != project.readme
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        FormField("Project name", required = true) { TextInput(title, { title = it }, Modifier.fillMaxWidth()) }
        FormField("Short description") { TextInput(description, { description = it }, Modifier.fillMaxWidth(), maxLines = 4) }
        FormField("README") { MarkdownEditor(readme, { readme = it }, placeholder = "What is this project about?", minLines = 5) }
        Button(
            "Save changes",
            { admin.saveDetails(title.trim(), description.trim(), readme) { toaster.show("Saved") } },
            variant = ButtonVariant.Primary,
            enabled = isChanged && title.isNotBlank(),
            loading = saving && isChanged,
        )
    }
}

@Composable
private fun Repositories(project: Project, admin: ProjectAdmin) {
    var choosing by remember { mutableStateOf(false) }
    SectionHeader("Linked repositories", count = project.repositories.size) { Button("Link", { choosing = true }, size = ButtonSize.Small) }
    project.repositories.forEach { repo ->
        ActionListItem("${repo.repo}", icon = Octicons.Repo16, trailing = {
            IconButton(Octicons.X16, "Unlink ${repo.repo}", { admin.unlinkRepository(repo) }, iconSize = 16.dp)
        })
    }
    if (choosing) RepositoryPicker("Link a repository", project.summary.owner, emptyList(), admin::linkRepository) { choosing = false }
}

private val roles = listOf(
    ProjectV2Roles.READER to "Read", ProjectV2Roles.WRITER to "Write", ProjectV2Roles.ADMIN to "Admin", ProjectV2Roles.NONE to "No access",
)

/** GitHub lets apps change who has access, but not see it. */
@Composable
private fun Access(project: Project, admin: ProjectAdmin) {
    val navigator = LocalNavigator.current
    val owner = project.summary.owner
    var choosingPerson by remember { mutableStateOf(false) }
    var choosingTeam by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Person?>(null) }
    SectionHeader("Manage access")
    ActionListItem("Invite or change a person…", icon = Octicons.Person16, onClick = { choosingPerson = true })
    if (owner.isOrg) ActionListItem("Invite or change a team…", icon = Octicons.People16, onClick = { choosingTeam = true })
    ActionListItem("See who has access on github.com", icon = Octicons.LinkExternal16, onClick = {
        navigator.openInBrowser("${project.summary.url}/settings/access")
    })
    if (choosingPerson) {
        PeoplePicker(
            emptyList(),
            { chosen = it.firstOrNull()?.toPerson() },
            { choosingPerson = false },
            title = "Choose a person",
            multiSelect = false,
        )
    }
    if (choosingTeam) TeamPicker(owner.login, { chosen = it }) { choosingTeam = false }
    chosen?.let { person ->
        BottomSheet({ chosen = null }, "Role of ${person.login}") {
            roles.forEach { (role, title) ->
                ActionListItem(title, danger = role == ProjectV2Roles.NONE, onClick = {
                    admin.setRole(person, role)
                    chosen = null
                })
            }
        }
    }
}

@Composable
private fun TeamPicker(org: String, onSelect: (Person) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val found = rememberSearch(query, org) { text ->
        query(FindTeamsQuery(org, text.ifEmpty { null })).organization?.teams?.nodes.orEmpty().mapNotNull { team ->
            team?.let { Person(it.id, it.name, it.avatarUrl, isTeam = true) }
        }
    }
    SelectPanel(
        "Choose a team", found.items, emptySet(), { teams -> teams.firstOrNull()?.let(onSelect) }, onDismiss, { it.login },
        multiSelect = false,
        loading = found.loading,
        placeholder = "Search teams",
        emptyText = found.error ?: "No teams match",
        onSearch = { query = it },
    ) { Text(it.login) }
}

@Composable
private fun DangerZone(project: Project, admin: ProjectAdmin) {
    val navigator = LocalNavigator.current
    val summary = project.summary
    var copying by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    ActionListItem(
        "Copy project",
        description = "Views, fields and drafts, without issues.",
        icon = Octicons.Duplicate16,
        onClick = { copying = true },
    )
    if (summary.isClosed) {
        ActionListItem("Reopen project", icon = Octicons.Project16, onClick = { admin.setClosed(false) })
    } else {
        ActionListItem(
            "Close project",
            description = "It stays readable and can be reopened.",
            icon = Octicons.Archive16,
            onClick = { admin.setClosed(true) },
        )
    }
    ActionListItem("Delete project", icon = Octicons.Trash16, danger = true, onClick = { deleting = true })
    if (copying) {
        TextDialog("Copy project", "[COPY] ${summary.title}", { copying = false }, required = true, confirmText = "Copy") { title ->
            admin.copy(title, includeDrafts = true) { navigator.navigate(it.route) }
        }
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete project?",
            text = "All views, fields, drafts and field values will be gone for good. Issues and pull requests stay.",
            confirmText = "Delete this project",
            onConfirm = { admin.delete(navigator::back) },
            onDismiss = { deleting = false },
            danger = true,
            confirmationPhrase = summary.title,
        )
    }
}
