package io.github.kuucheen.bettergithub.feature.projects.item

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.ui.route
import io.github.kuucheen.bettergithub.feature.projects.model.ItemKind
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.project.ItemsController
import io.github.kuucheen.bettergithub.feature.projects.shared.RepositoryPicker
import io.github.kuucheen.bettergithub.feature.projects.shared.rememberCopy

@Composable
internal fun ItemMenu(item: ProjectItem, project: Project, items: ItemsController, onEditTitle: () -> Unit, onDismiss: () -> Unit) {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    var converting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val canUpdate = project.canUpdate
    val url = item.route?.let(navigator::webUrl)
    val menu = listOfNotNull(
        MenuItem(
            "Edit title", Octicons.Pencil16, onClick = onEditTitle,
        ).takeIf { canUpdate && (item.kind == ItemKind.Draft || item.canEditContent) },
        MenuItem("Convert to issue", Octicons.IssueOpened16) { converting = true }.takeIf { canUpdate && item.kind == ItemKind.Draft },
        url?.let { MenuItem("Copy link", Octicons.Link16) { copy(it, "Link copied") } },
        url?.let { MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(it) } },
        MenuItem("Move to top", Octicons.MoveToTop16, startsGroup = true) { items.move(item, null) }.takeIf { canUpdate },
        MenuItem("Move to bottom", Octicons.MoveToBottom16) {
            items.state.value.items.lastOrNull()?.let { items.move(item, it.id) }
        }.takeIf { canUpdate },
        MenuItem("Archive", Octicons.Archive16, startsGroup = true) {
            onDismiss()
            items.archive(item)
        }.takeIf { canUpdate },
        MenuItem("Delete from project", Octicons.Trash16, danger = true) { deleting = true }.takeIf { canUpdate },
    )
    if (menu.isNotEmpty()) ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Item options") }
    if (converting) {
        RepositoryPicker(
            "Convert to issue in", project.summary.owner, project.repositories, { items.convertToIssue(item, it) }, { converting = false },
        )
    }
    if (deleting) {
        ConfirmDialog(
            title = "Delete item?",
            text = if (item.kind == ItemKind.Draft) {
                "This draft will be deleted for good."
            } else {
                "The item and its field values will be removed from this project. The issue or pull request itself stays."
            },
            confirmText = "Delete",
            onConfirm = {
                onDismiss()
                items.delete(item)
            },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}
