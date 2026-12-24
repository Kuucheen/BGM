package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.code.push.FileEdit
import io.github.kuucheen.bettergithub.feature.code.push.PushSheet
import io.github.kuucheen.bettergithub.feature.code.push.afterPush
import io.github.kuucheen.bettergithub.feature.code.shared.isSha
import io.github.kuucheen.bettergithub.feature.code.shared.joinPath
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import kotlinx.coroutines.launch

/** The limit of github.com for files added in the browser. */
private const val LARGEST_UPLOAD = 25_000_000L

/** Creates a file in [folder], or uploads some from the device. */
@Composable
fun AddFileMenu(folder: Folder) {
    val navigator = LocalNavigator.current
    val toaster = LocalToaster.current
    val scope = rememberCoroutineScope()
    val location = folder.location
    val header = rememberRepoHeader(location.repo)
    var uploads by remember { mutableStateOf<List<FileEdit>>(emptyList()) }
    val picker = rememberFilePickerLauncher(mode = FileKitMode.Multiple()) { files ->
        val chosen = files.orEmpty()
        if (chosen.sumOf { it.size() } > LARGEST_UPLOAD) {
            toaster.show("Files can have up to ${formatBytes(LARGEST_UPLOAD)} altogether. Use Git for bigger ones.")
        } else {
            scope.launch { uploads = chosen.map { FileEdit(joinPath(location.path, it.name), it.readBytes()) } }
        }
    }
    // Files can only be added on top of a branch.
    if (header == null || header.isArchived || location.ref?.let(::isSha) == true) return
    val items = listOf(
        MenuItem("Create new file", Octicons.Plus16) {
            navigator.navigate(Route.EditFile(location.repo, folder.ref, location.path, isNew = true))
        },
        MenuItem("Upload files", Octicons.Upload16) { picker.launch() },
    )
    ActionMenu(items) { open -> IconButton(Octicons.Plus16, "Add file", open, bordered = true, iconSize = 16.dp) }
    if (uploads.isNotEmpty()) {
        val close = { uploads = emptyList() }
        PushSheet(location.repo, folder.ref, folder.commit.ifEmpty { null }, uploads, onDismiss = close, onPushed = { result ->
            close()
            navigator.afterPush(location.repo, result) {}
        })
    }
}
