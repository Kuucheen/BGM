package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.route
import io.github.kuucheen.bettergithub.core.ui.titleText
import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.board.ItemIcon
import io.github.kuucheen.bettergithub.feature.projects.board.reference
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import kotlinx.coroutines.flow.update
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

class ArchiveModel(private val projectId: String, github: GitHubClient) : ScreenModel() {
    private val api = ItemApi(github)

    val items: Pager<ProjectItem> = pager(ProjectItem::id) { cursor -> api.page(projectId, cursor, archived = true) }
    private var wasOpened = false

    /** More items may have been archived since the page was open the last time. */
    fun onOpen() {
        if (wasOpened) items.refresh()
        wasOpened = true
    }

    fun restore(item: ProjectItem, onDone: (ProjectItem) -> Unit) = remove(item) {
        api.restore(projectId, item.id)
        onDone(item)
        showMessage("Restored \"${item.title}\"")
    }

    fun delete(item: ProjectItem) = remove(item) { api.delete(projectId, item.id) }

    private fun remove(item: ProjectItem, change: suspend () -> Unit) {
        val before = items.state.value.items
        items.update { it - item }
        action("item-${item.id}", onError = { items.update { before } }, block = change)
    }
}

@Composable
internal fun ArchivePage(
    project: Project,
    onRestored: (ProjectItem) -> Unit,
    onClose: () -> Unit,
    model: ArchiveModel = koinViewModel(key = "archive-${project.id}") { parametersOf(project.id) },
) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf<ProjectItem?>(null) }
    ShowMessages(model)
    LaunchedEffect(model) { model.onOpen() }
    Column(Modifier.fillMaxSize()) {
        TopBar("Archived items", subtitle = project.summary.title, onBack = onClose)
        PagedList(
            model.items,
            { it.id },
            empty = {
                Blankslate(
                    "No archived items",
                    description = "Archived items keep their field values and can be restored.",
                    icon = Octicons.Archive24,
                )
            },
        ) { item ->
            val menu = listOf(
                MenuItem("Restore", Octicons.History16) { model.restore(item, onRestored) },
                MenuItem("Delete from project", Octicons.Trash16, danger = true) { deleting = item },
            )
            ActionListItem(
                onClick = item.route?.let { { navigator.navigate(it) } },
                leading = { ItemIcon(item) },
                trailing = if (project.canUpdate) ({ ActionMenu(menu) { open -> KebabButton(open) } }) else null,
            ) {
                Text(titleText(item.title), maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(item.reference, style = PrimerTheme.typography.caption, color = PrimerTheme.colors.foreground.muted)
            }
        }
    }
    deleting?.let { item ->
        ConfirmDialog(
            "Delete item?", "\"${item.title}\" will be removed from this project with its field values.", "Delete",
            { model.delete(item) }, { deleting = null }, danger = true,
        )
    }
}
