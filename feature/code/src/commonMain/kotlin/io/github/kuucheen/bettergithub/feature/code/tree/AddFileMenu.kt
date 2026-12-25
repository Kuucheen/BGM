package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.push.PushSheet
import io.github.kuucheen.bettergithub.feature.code.push.afterPush
import io.github.kuucheen.bettergithub.feature.code.shared.isSha
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import kotlinx.coroutines.launch

/** Creates a file in [folder], or uploads some from the device. */
@Composable
fun AddFileMenu(folder: Folder, model: TreeModel) {
    val navigator = LocalNavigator.current
    val location = folder.location
    val header = rememberRepoHeader(location.repo)
    val uploads by model.uploads.collectAsStateWithLifecycle()
    val picker = rememberFilePickerLauncher(mode = FileKitMode.Multiple()) { files ->
        if (!files.isNullOrEmpty()) model.prepareUploads(files, location.path)
    }
    // Files can only be added on top of a branch.
    if (header == null || header.isArchived || location.ref?.let(::isSha) == true) return
    val items = listOf(
        MenuItem("Create new file", Octicons.Plus16) {
            navigator.navigate(Route.EditFile(location.repo, folder.ref, location.path.folderPrefix(), isNew = true))
        },
        MenuItem("Upload files", Octicons.Upload16) { picker.launch() },
    )
    ActionMenu(items) { open -> IconButton(Octicons.Plus16, "Add file", open, bordered = true, iconSize = 16.dp) }
    if (uploads.isNotEmpty()) {
        PushSheet(location.repo, folder.ref, folder.commit.ifEmpty { null }, uploads, model::forgetUploads, onPushed = { result ->
            model.forgetUploads()
            navigator.afterPush(location.repo, result) {}
        })
    }
}

/** The slash at the end tells folders such as `node.js` from files. */
private fun String.folderPrefix() = if (isEmpty()) "" else "$this/"
