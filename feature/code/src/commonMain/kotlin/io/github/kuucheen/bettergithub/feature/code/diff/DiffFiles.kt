package io.github.kuucheen.bettergithub.feature.code.diff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.DiffFileOptions
import io.github.kuucheen.bettergithub.core.code.DiffSummary
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.code.diffFile
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import kotlinx.coroutines.launch

/** Bigger diffs start folded, as on github.com. */
private const val MANY_CHANGES = 600

/** Which files of a diff are folded, and where each of them starts in the list. */
@Stable
class DiffFilesState(val list: LazyListState) {
    private var toggled by mutableStateOf(emptySet<String>())
    private val positions = mutableMapOf<String, Int>()

    fun isCollapsed(file: DiffFile): Boolean = (file.path in toggled) != (file.additions + file.deletions > MANY_CHANGES)

    fun toggle(file: DiffFile) {
        toggled = if (file.path in toggled) toggled - file.path else toggled + file.path
    }

    suspend fun scrollTo(file: DiffFile) {
        positions[file.path]?.let { list.scrollToItem(it) }
    }

    /** Adds [files] to the list and remembers where they are. */
    fun addFiles(scope: CountingScope, files: List<DiffFile>, options: (DiffFile) -> DiffFileOptions) {
        positions.clear()
        files.forEach { file ->
            positions[file.path] = scope.count
            scope.diffFile(file, options(file))
        }
    }
}

@Composable
fun rememberDiffFilesState(): DiffFilesState {
    val list = rememberLazyListState()
    return remember(list) { DiffFilesState(list) }
}

/** Counts the entries of a list while it is put together, because lists don't tell. */
class CountingScope(private val target: LazyListScope) : LazyListScope by target {
    var count = 0
        private set

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        count++
        target.item(key, contentType, content)
    }

    override fun items(count: Int, key: ((Int) -> Any)?, contentType: (Int) -> Any?, itemContent: @Composable LazyItemScope.(Int) -> Unit) {
        this.count += count
        target.items(count, key, contentType, itemContent)
    }

    override fun stickyHeader(key: Any?, contentType: Any?, content: @Composable LazyItemScope.(Int) -> Unit) {
        count++
        target.stickyHeader(key, contentType, content)
    }
}

/** The number of changes, with a button that opens the list of files. */
@Composable
fun DiffHeader(files: List<DiffFile>, total: Int, additions: Int, deletions: Int, state: DiffFilesState, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var choosing by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { DiffSummary(total, additions, deletions) }
        IconButton(Octicons.ListUnordered16, "Show changed files", { choosing = true }, enabled = files.isNotEmpty(), iconSize = 16.dp)
    }
    if (choosing) {
        FilesSheet(files, onSelect = { file -> scope.launch { state.scrollTo(file) } }, onDismiss = { choosing = false })
    }
}

@Composable
private fun FilesSheet(files: List<DiffFile>, onSelect: (DiffFile) -> Unit, onDismiss: () -> Unit) {
    var filter by remember { mutableStateOf("") }
    val visible = remember(files, filter) { files.filter { it.path.contains(filter.trim(), ignoreCase = true) } }
    BottomSheet(onDismiss, "Changed files", scrollable = false) {
        SearchInput(filter, { filter = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), placeholder = "Filter changed files")
        LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            items(visible, key = { it.path }) { file ->
                FileRow(file) {
                    onDismiss()
                    onSelect(file)
                }
            }
        }
    }
}

@Composable
private fun FileRow(file: DiffFile, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    val (icon, tint) = when (file.change) {
        FileChange.Added, FileChange.Copied -> Octicons.DiffAdded16 to colors.foreground.success
        FileChange.Deleted -> Octicons.DiffRemoved16 to colors.foreground.danger
        FileChange.Renamed -> Octicons.DiffRenamed16 to colors.foreground.muted
        FileChange.Modified, FileChange.Unchanged -> Octicons.DiffModified16 to colors.foreground.attention
    }
    ActionListItem(
        onClick = onClick,
        leading = { Octicon(icon, file.change.name, tint = tint) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("+${file.additions}", style = PrimerTheme.typography.caption, color = colors.foreground.success)
                Text("−${file.deletions}", style = PrimerTheme.typography.caption, color = colors.foreground.danger)
            }
        },
    ) {
        Text(file.path.substringAfterLast('/'), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val folder = file.path.substringBeforeLast('/', "")
        if (folder.isNotEmpty()) {
            Text(
                folder,
                style = PrimerTheme.typography.caption,
                color = colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis,
            )
        }
    }
}
