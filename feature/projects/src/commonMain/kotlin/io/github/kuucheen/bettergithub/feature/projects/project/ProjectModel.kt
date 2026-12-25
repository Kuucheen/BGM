package io.github.kuucheen.bettergithub.feature.projects.project

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Immutable
import androidx.lifecycle.viewModelScope
import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateProjectV2ViewInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.ProjectV2ViewConfigurationInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateProjectV2ViewInput
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.api.toProject
import io.github.kuucheen.bettergithub.feature.projects.api.toView
import io.github.kuucheen.bettergithub.feature.projects.graphql.CreateViewMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.DeleteViewMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectDetailsQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.UpdateViewMutation
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectView
import io.github.kuucheen.bettergithub.feature.projects.model.ViewArrangement
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.model.today
import io.github.kuucheen.bettergithub.feature.projects.view.BoardColumn
import io.github.kuucheen.bettergithub.feature.projects.view.ItemGroup
import io.github.kuucheen.bettergithub.feature.projects.view.ViewContent
import io.github.kuucheen.bettergithub.feature.projects.view.contentOf
import io.github.kuucheen.bettergithub.feature.projects.view.idBefore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.number

/** One view of a project, ready to be drawn. */
@Immutable
data class ProjectScreenState(
    val project: Project,
    /** All views with the user's unsaved changes. */
    val views: List<ProjectView>,
    val view: ProjectView,
    /** [view] as GitHub knows it. */
    val savedView: ProjectView,
    val slice: String?,
    val content: ViewContent,
    val items: ItemsState,
) {
    /** Whether something changed that can be saved on GitHub. */
    val hasUnsavedChanges: Boolean
        get() = view.filter != savedView.filter || view.layout != savedView.layout || view.visibleFields != savedView.visibleFields

    val isRearranged: Boolean get() = view.arrangement != savedView.arrangement
}

class ProjectModel(
    private val route: Route.Project,
    private val github: GitHubClient,
    private val arrangements: ArrangementStore,
) : ScreenModel() {
    val project: Loader<Project> = loader {
        github.cachedQuery(ProjectDetailsQuery(route.owner, route.number)).map { cached ->
            val project = cached.value.toProject() ?: throw GitHubException.NotFound()
            val needsScope = project.summary.canUpdate && github.scopes.value?.contains(WRITE_SCOPE) == false
            Cached(project.copy(needsWriteScope = needsScope), cached.isFresh)
        }
    }

    val items = ItemsController(ItemApi(github), { project.state.value.valueOrNull }, viewModelScope, ::showMessage)
    val admin = ProjectAdmin(github, project, ::showMessage) { key, undo, block -> action(key, undo?.let { { _ -> it() } }, block) }

    private val changedViews = MutableStateFlow<Map<String, ProjectView>>(emptyMap())
    private val selectedView = MutableStateFlow(route.view)
    private val slice = MutableStateFlow<String?>(null)

    /** Null until the project itself is loaded. */
    val screen: StateFlow<ProjectScreenState?> =
        combine(project.state, items.state, changedViews, selectedView, slice) { project, items, changed, selected, slice ->
            project.valueOrNull?.let { screenOf(it, items, changed, selected, slice) }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            project.state.first { it is LoadState.Loaded }
            items.refresh()
        }
    }

    private fun screenOf(
        project: Project,
        items: ItemsState,
        changed: Map<String, ProjectView>,
        selected: Int?,
        slice: String?,
    ): ProjectScreenState {
        val saved = project.views.ifEmpty { listOf(project.allItemsView()) }
        val views = saved.map { view -> changed[view.id] ?: arrangements.load(view.id)?.let { view.copy(arrangement = it) } ?: view }
        val view = views.firstOrNull { it.number == selected } ?: views.first()
        val content = contentOf(view, project.fields, items.items, slice, project.viewer, today())
        return ProjectScreenState(project, views, view, saved.first { it.id == view.id }, slice, content, items)
    }

    private fun Project.allItemsView() =
        ProjectView("", 1, "Items", ViewLayout.TABLE_LAYOUT, "", fields.map { it.id }, ViewArrangement())

    fun refresh() {
        project.refresh()
        items.refresh()
    }

    fun selectView(view: ProjectView) {
        slice.value = null
        selectedView.value = view.number
    }

    fun selectSlice(key: String?) {
        slice.value = key
    }

    fun changeView(view: ProjectView) {
        val current = screen.value ?: return
        if (view.arrangement.sliceBy != current.view.arrangement.sliceBy) slice.value = null
        changedViews.update { it + (view.id to view) }
        arrangements.save(view.id, view.arrangement.takeIf { it != current.savedView.arrangement })
    }

    fun resetView(view: ProjectView) {
        slice.value = null
        arrangements.save(view.id, null)
        changedViews.update { it - view.id }
    }

    /** Saves what GitHub lets apps save: name, layout, filter and visible fields. */
    fun saveView(view: ProjectView) {
        val input = UpdateProjectV2ViewInput(
            viewId = view.id,
            name = Optional.present(view.name),
            filter = Optional.present(view.filter),
            layout = Optional.present(view.layout),
            configuration = Optional.present(ProjectV2ViewConfigurationInput(Optional.present(view.visibleFields))),
        )
        action(SAVE_VIEW) {
            github.mutate(UpdateViewMutation(input))
            project.update { project ->
                project.copy(views = project.views.map { if (it.id == view.id) view.copy(arrangement = it.arrangement) else it })
            }
            changedViews.update { it - view.id }
            showMessage("Saved \"${view.name}\"")
        }
    }

    /** Changes the name only, so that nothing else the user changed in this view is saved or lost. */
    fun renameView(view: ProjectView, name: String) {
        action(SAVE_VIEW) {
            github.mutate(UpdateViewMutation(UpdateProjectV2ViewInput(viewId = view.id, name = Optional.present(name))))
            project.update { project -> project.copy(views = project.views.map { if (it.id == view.id) it.copy(name = name) else it }) }
            changedViews.update { changed -> changed[view.id]?.let { changed + (view.id to it.copy(name = name)) } ?: changed }
        }
    }

    fun createView(name: String, layout: ViewLayout) {
        val id = project.state.value.valueOrNull?.id ?: return
        action(SAVE_VIEW) {
            val view = github.mutate(CreateViewMutation(CreateProjectV2ViewInput(projectId = id, name = name, layout = layout)))
                .createProjectV2View?.projectV2View?.viewFields?.toView() ?: throw GitHubException.Unexpected(
                    "GitHub didn't return the new view.",
                )
            project.update { it.copy(views = it.views + view) }
            selectView(view)
        }
    }

    fun deleteView(view: ProjectView) {
        action(SAVE_VIEW) {
            github.mutate(DeleteViewMutation(view.id))
            project.update { project -> project.copy(views = project.views.filter { it.id != view.id }) }
            resetView(view)
        }
    }

    /**
     * Puts a card into another column or lane of a board, in front of the card [beforeId] or at the end when that is null.
     * Empty columns have no lanes. A card dropped there keeps the group it has.
     */
    fun drop(item: ProjectItem, column: BoardColumn, lane: ItemGroup?, beforeId: String?) {
        val screen = screen.value ?: return
        val inPlace = screen.view.arrangement.sortBy.isEmpty()
        val others = lane?.items.orEmpty().filter { it.id != item.id }
        screen.content.columnField?.let { if (item.canEdit(it)) items.setValue(item, it, column.group.value) }
        screen.content.groupField?.let { if (lane != null && item.canEdit(it)) items.setValue(item, it, lane.value) }
        if (!inPlace || others.isEmpty()) return
        val rest = screen.items.items.filter { it.id != item.id }
        items.move(item, if (beforeId == null) others.last().id else rest.idBefore(beforeId))
    }

    companion object {
        const val SAVE_VIEW = "save-view"
        private const val WRITE_SCOPE = "project"
    }
}
