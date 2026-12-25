package io.github.kuucheen.bettergithub.feature.projects.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonSize
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.ProgressBar
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Refreshable
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.projects.board.Board
import io.github.kuucheen.bettergithub.feature.projects.board.BoardActions
import io.github.kuucheen.bettergithub.feature.projects.item.AddItemSheet
import io.github.kuucheen.bettergithub.feature.projects.item.FieldEditor
import io.github.kuucheen.bettergithub.feature.projects.item.ItemSheet
import io.github.kuucheen.bettergithub.feature.projects.item.MoveSheet
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.roadmap.Roadmap
import io.github.kuucheen.bettergithub.feature.projects.settings.AboutPage
import io.github.kuucheen.bettergithub.feature.projects.settings.ArchivePage
import io.github.kuucheen.bettergithub.feature.projects.settings.FieldsPage
import io.github.kuucheen.bettergithub.feature.projects.settings.SettingsPage
import io.github.kuucheen.bettergithub.feature.projects.settings.StatusUpdatesPage
import io.github.kuucheen.bettergithub.feature.projects.settings.WorkflowsPage
import io.github.kuucheen.bettergithub.feature.projects.shared.OnBack
import io.github.kuucheen.bettergithub.feature.projects.shared.icon
import io.github.kuucheen.bettergithub.feature.projects.table.Table
import io.github.kuucheen.bettergithub.feature.projects.table.TableActions
import io.github.kuucheen.bettergithub.feature.projects.view.BoardColumn
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewOptionsSheet
import io.github.kuucheen.bettergithub.feature.projects.view.ViewToolbar
import kotlinx.datetime.number
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The parts of a project. They share its data, so they are pages of one screen. */
internal enum class ProjectPage { Items, About, Updates, Archive, Workflows, Settings, Fields }

@Composable
fun ProjectScreen(route: Route.Project, model: ProjectModel = koinViewModel { parametersOf(route) }) {
    var page by rememberSaveable { mutableStateOf(ProjectPage.Items) }
    val state by model.project.state.collectAsStateWithLifecycle()
    val project = state.valueOrNull
    ShowMessages(model)
    if (project == null || page == ProjectPage.Items) {
        ItemsPage(route, model) { page = it }
        return
    }
    val close = { page = if (page == ProjectPage.Fields) ProjectPage.Settings else ProjectPage.Items }
    OnBack(onBack = close)
    when (page) {
        ProjectPage.About -> AboutPage(project, onUpdates = { page = ProjectPage.Updates }, onClose = close)
        ProjectPage.Updates -> StatusUpdatesPage(project, onChanged = model.project::refresh, onClose = close)
        ProjectPage.Archive -> ArchivePage(project, onRestored = model.items::show, onClose = close)
        ProjectPage.Workflows -> WorkflowsPage(project, onClose = close)
        ProjectPage.Fields -> FieldsPage(project, model, onClose = close)
        else -> SettingsPage(project, model, onFields = { page = ProjectPage.Fields }, onClose = close)
    }
}

@Composable
private fun ItemsPage(route: Route.Project, model: ProjectModel, onPage: (ProjectPage) -> Unit) {
    val navigator = LocalNavigator.current
    val screen by model.screen.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf<NewItemPlace?>(null) }
    var openItem by rememberSaveable { mutableStateOf<String?>(null) }
    val current = screen
    val summary = current?.project?.summary
    Column(Modifier.fillMaxSize()) {
        TopBar(
            title = summary?.title ?: "Project",
            subtitle = summary?.let { "${it.owner.login} #${it.number}" } ?: route.owner,
            onBack = navigator::back,
            onTitleClick = if (current == null) null else ({ onPage(ProjectPage.About) }),
            divider = current == null,
        ) {
            if (current?.project?.canUpdate == true) IconButton(Octicons.Plus24, "Add item", { adding = NewItemPlace() })
            ProjectMenu(route, current?.project, model, onPage)
        }
        if (current == null) {
            LoadContent(model.project) { }
        } else {
            UnderlineNav(
                current.views.map { NavTab(it.name, it.layout.icon) },
                current.views.indexOf(current.view),
                { model.selectView(current.views[it]) },
            )
            ItemsView(current, model, { openItem = it.id }, { adding = it })
        }
    }
    if (current == null) return
    current.items.items.firstOrNull { it.id == openItem }?.let { item -> ItemSheet(item, current.project, model.items) { openItem = null } }
    adding?.let { place ->
        AddItemSheet(current.project, place.title, { new ->
            model.items.add(new, current.content.impliedValues + place.values) { }
        }) { adding = null }
    }
}

/** The column or group an item is added to, and the values it gets there. */
private class NewItemPlace(val title: String? = null, val values: Map<ProjectField, FieldValue> = emptyMap()) {
    constructor(field: ProjectField?, group: ItemGroup) : this(
        group.title.ifEmpty { null },
        if (field == null || group.value == null) emptyMap() else mapOf(field to group.value),
    )
}

@Composable
private fun ItemsView(screen: ProjectScreenState, model: ProjectModel, onOpen: (ProjectItem) -> Unit, onAdd: (NewItemPlace) -> Unit) {
    var showsOptions by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<String, ProjectField>?>(null) }
    val view = screen.view
    val content = screen.content
    val canUpdate = screen.project.canUpdate
    val arrange = { change: ViewArrangement -> model.changeView(view.copy(arrangement = change)) }
    val addToGroup = { group: ItemGroup -> onAdd(NewItemPlace(content.groupField, group)) }.takeIf { canUpdate }
    Column(Modifier.fillMaxSize()) {
        ViewToolbar(screen, model) { showsOptions = true }
        LoadingProgress(screen.items, model.items::retry)
        if (screen.project.needsWriteScope) {
            Banner(
                "Your token can only read projects. Sign in again with the scope \"project\" to change them.",
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                BannerVariant.Warning,
            )
        }
        Divider()
        Refreshable(screen.items.loading, model::refresh) {
            when {
                content.count == 0 && (view.layout != ViewLayout.BOARD_LAYOUT || screen.items.loading) -> EmptyView(screen)
                view.layout == ViewLayout.BOARD_LAYOUT -> Board(
                    content,
                    view.id,
                    isSorted = view.arrangement.sortBy.isNotEmpty(),
                    BoardActions(
                        onOpen = onOpen,
                        onDrop = model::drop.takeIf { canUpdate },
                        onMenu = { item: ProjectItem -> moving = item.id }.takeIf { canUpdate },
                        onAdd = { column: BoardColumn -> onAdd(NewItemPlace(content.columnField, column.group)) }.takeIf { canUpdate },
                    ),
                )
                view.layout == ViewLayout.ROADMAP_LAYOUT ->
                    Roadmap(content, view.id, view.arrangement.zoom, { arrange(view.arrangement.copy(zoom = it)) }, onOpen, addToGroup)
                else -> Table(
                    content,
                    view.id,
                    view.arrangement.sortBy,
                    TableActions(
                        onOpen = onOpen,
                        onEdit = { item: ProjectItem, field: ProjectField -> editing = item.id to field }.takeIf { canUpdate },
                        onSort = { arrange(view.arrangement.copy(sortBy = listOfNotNull(it))) },
                        onGroup = { arrange(view.arrangement.copy(groupBy = it.id)) },
                        onHide = { field -> model.changeView(view.copy(visibleFields = view.visibleFields - field.id)) },
                        onAdd = addToGroup,
                    ),
                )
            }
        }
    }
    if (showsOptions) ViewOptionsSheet(screen, model) { showsOptions = false }
    val columnField = content.columnField
    screen.items.items.firstOrNull { it.id == moving }?.let { item ->
        if (columnField != null) MoveSheet(item, columnField, model.items, { onOpen(item) }) { moving = null }
    }
    editing?.let { (id, field) ->
        val item = screen.items.items.firstOrNull { it.id == id }
        if (item != null) FieldEditor(item, field, { model.items.setValue(item, field, it) }) { editing = null }
    }
}

/** Projects can have over a thousand items, which arrive a hundred at a time. */
@Composable
private fun LoadingProgress(items: ItemsState, onRetry: () -> Unit) {
    val total = items.total
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val muted = PrimerTheme.colors.foreground.muted
        if (items.error != null) {
            Text(items.error.message, Modifier.weight(1f), style = PrimerTheme.typography.bodySmall, color = muted)
            Button("Try again", onRetry, Modifier.padding(bottom = 8.dp), size = ButtonSize.Small)
        } else if (items.loading && total != null && items.items.size < total) {
            ProgressBar(
                items.items.size.toFloat() / total,
                Modifier.weight(1f).padding(bottom = 8.dp),
                PrimerTheme.colors.background.accentEmphasis,
                4.dp,
            )
            Text(
                "${formatNumber(items.items.size)} of ${formatNumber(total)}",
                Modifier.padding(bottom = 8.dp),
                style = PrimerTheme.typography.caption,
                color = muted,
            )
        }
    }
}

@Composable
private fun EmptyView(screen: ProjectScreenState) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        when {
            screen.items.loading -> SkeletonList(avatar = false)
            screen.items.items.isEmpty() ->
                Blankslate(
                    "No items yet", description = "Add issues, pull requests or drafts to start planning.", icon = Octicons.Project24,
                )
            else -> Blankslate("No items match", description = "Change the filter of this view to see more.", icon = Octicons.Filter24)
        }
    }
}
