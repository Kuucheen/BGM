package io.github.kuucheen.bettergithub.feature.projects.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatCount
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.FilterBar
import io.github.kuucheen.bettergithub.core.designsystem.FilterChip
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SelectPanel
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.RepoTab
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.RepoScaffold
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectSummary
import io.github.kuucheen.bettergithub.feature.projects.shared.rememberSearch
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val TYPING_PAUSE_MILLIS = 350L

/** The "Projects" tab of a repository. */
@Composable
fun RepoProjectsScreen(repo: RepoId, model: ProjectListModel = koinViewModel { parametersOf(ProjectPlace.InRepo(repo)) }) {
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    var creating by rememberSaveable { mutableStateOf(false) }
    var linking by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    val menu = if (canWrite) listOf(MenuItem("Link a project", Octicons.Link16) { linking = true }) else emptyList()
    RepoScaffold(
        repo,
        RepoTab.Projects,
        menu = menu,
        actions = { if (canWrite) IconButton(Octicons.Plus24, "New project", { creating = true }) },
    ) { ProjectList(model, canUnlink = canWrite, emptyText = "This repository has no projects linked to it.") }
    if (creating) CreateProjectSheet(model) { creating = false }
    if (linking) LinkProjectPanel(repo.owner, model) { linking = false }
}

/** The projects of a person or an organization. */
@Composable
fun OwnerProjectsScreen(login: String, model: ProjectListModel = koinViewModel { parametersOf(ProjectPlace.OfOwner(login)) }) {
    val navigator = LocalNavigator.current
    val info by model.info.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    ShowMessages(model)
    Column {
        TopBar("Projects", subtitle = login, onBack = navigator::back) {
            if (info?.canCreate == true) IconButton(Octicons.Plus24, "New project", { creating = true })
        }
        ProjectList(
            model, canUnlink = false, emptyText = "Projects bring issues and pull requests together on boards, tables and roadmaps.",
        )
    }
    if (creating) CreateProjectSheet(model) { creating = false }
}

@Composable
private fun ProjectList(model: ProjectListModel, canUnlink: Boolean, emptyText: String) {
    val navigator = LocalNavigator.current
    val filter by model.filter.collectAsStateWithLifecycle()
    LaunchedEffect(model) { model.onOpen() }
    Column {
        Filters(filter, model)
        Divider()
        PagedList(
            pager = model.projects,
            key = { it.id },
            empty = {
                val noun = if (filter.templates) "templates" else "projects"
                when {
                    filter.text.isNotBlank() -> Blankslate("No $noun match", icon = Octicons.Project24)
                    else -> Blankslate(
                        "No ${if (filter.closed) "closed" else "open"} $noun", description = emptyText, icon = Octicons.Project24,
                    )
                }
            },
        ) { project ->
            val menu = if (canUnlink) listOf(
                MenuItem("Unlink from repository", Octicons.Unlink16) { model.unlink(project) },
            ) else emptyList()
            ProjectRow(project, { navigator.navigate(project.route) }, menu)
        }
    }
}

@Composable
private fun Filters(filter: ProjectListFilter, model: ProjectListModel) {
    val info by model.info.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(filter.text) }
    LaunchedEffect(text) {
        if (text == model.filter.value.text) return@LaunchedEffect
        delay(TYPING_PAUSE_MILLIS)
        model.filter(model.filter.value.copy(text = text))
    }
    SearchInput(text, { text = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), "Search projects")
    FilterBar {
        fun title(name: String, count: Int?) = listOfNotNull(name, count?.let(::formatCount)).joinToString(" ")
        FilterChip(
            title("Open", info?.open),
            !filter.closed,
            { model.filter(filter.copy(closed = false)) },
            icon = Octicons.Project16,
            dropdown = false,
        )
        FilterChip(
            title("Closed", info?.closed),
            filter.closed,
            { model.filter(filter.copy(closed = true)) },
            icon = Octicons.Check16,
            dropdown = false,
        )
        FilterChip(
            "Templates", filter.templates, { model.filter(filter.copy(templates = !filter.templates)) },
            icon = Octicons.ProjectTemplate16, dropdown = false,
        )
        val sorts = ProjectSort.entries.map { MenuItem(it.title, selected = it == filter.sort) { model.filter(filter.copy(sort = it)) } }
        ActionMenu(sorts) { open -> FilterChip("Sort", filter.sort != ProjectSort.Updated, open) }
    }
}

@Composable
private fun CreateProjectSheet(model: ProjectListModel, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val info by model.info.collectAsStateWithLifecycle()
    val running by model.running.collectAsStateWithLifecycle()
    var title by rememberSaveable { mutableStateOf("") }
    var template by remember { mutableStateOf<ProjectSummary?>(null) }
    val login = info?.owner?.login ?: return
    val templates = rememberSearch("is:template is:open", login) { findProjects(login, it) }
    BottomSheet(onDismiss, "New project") {
        FormField("Project name", Modifier.padding(16.dp), required = true) {
            TextInput(title, { title = it }, Modifier.fillMaxWidth(), placeholder = "@$login's project")
        }
        if (templates.items.isNotEmpty()) {
            SectionHeader("Start from")
            ActionListItem("Empty project", icon = Octicons.Project16, selected = template == null, onClick = { template = null })
            templates.items.forEach {
                ActionListItem(
                    it.title,
                    description = it.description,
                    icon = Octicons.ProjectTemplate16,
                    selected = it == template,
                    onClick = { template = it },
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), Arrangement.End) {
            Button(
                "Create project",
                {
                    model.create(title.trim(), template) { project ->
                        onDismiss()
                        navigator.navigate(project.route)
                    }
                },
                variant = ButtonVariant.Primary,
                enabled = title.isNotBlank(),
                loading = ProjectListModel.CREATE in running,
            )
        }
    }
}

@Composable
private fun LinkProjectPanel(login: String, model: ProjectListModel, onDismiss: () -> Unit) {
    val linked by model.projects.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val found = rememberSearch(query, login) { findProjects(login, "is:open $it".trim()) }
    val linkedIds = linked.items.map { it.id }.toSet()
    SelectPanel(
        title = "Link a project",
        items = found.items.filter { it.id !in linkedIds },
        selected = emptySet(),
        onApply = { projects -> projects.forEach(model::link) },
        onDismiss = onDismiss,
        searchText = { it.title },
        loading = found.loading,
        placeholder = "Search projects of $login",
        emptyText = found.error ?: "No other projects",
        onSearch = { query = it },
    ) { project ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Octicon(Octicons.Project16, null, tint = PrimerTheme.colors.foreground.muted)
            Text(project.title, maxLines = 1)
        }
    }
}
