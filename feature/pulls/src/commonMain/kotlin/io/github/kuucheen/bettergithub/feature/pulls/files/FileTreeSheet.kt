package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.IconText

/** All changed files in their folders, for jumping to one of them. */
@Composable
fun FileTreeSheet(
    files: List<DiffFile>,
    viewed: Set<String>,
    commentCounts: Map<String, Int>,
    onSelect: (DiffFile) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember { mutableStateOf("") }
    var collapsed by remember { mutableStateOf(emptySet<String>()) }
    val rows = remember(files, filter, collapsed) {
        fileTree(files.filter { it.path.contains(filter.trim(), ignoreCase = true) }, if (filter.isBlank()) collapsed else emptySet())
    }
    BottomSheet(onDismiss, "Changed files", scrollable = false) {
        SearchInput(filter, { filter = it }, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), placeholder = "Filter changed files")
        LazyColumn(Modifier.fillMaxWidth().height(460.dp)) {
            if (rows.isEmpty()) item { Blankslate("No files match", icon = Octicons.Search24) }
            items(rows, key = { it.path }) { row ->
                val file = row.file
                if (file == null) {
                    FolderRow(row, isCollapsed = row.path in collapsed) {
                        collapsed = if (row.path in collapsed) collapsed - row.path else collapsed + row.path
                    }
                } else {
                    FileRow(row, file, file.path in viewed, commentCounts[file.path] ?: 0) {
                        onDismiss()
                        onSelect(file)
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(row: TreeRow, isCollapsed: Boolean, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    TreeLine(row.depth, onClick) {
        Octicon(if (isCollapsed) Octicons.ChevronRight16 else Octicons.ChevronDown16, null, tint = muted)
        Octicon(if (isCollapsed) Octicons.FileDirectoryFill16 else Octicons.FileDirectoryOpenFill16, null, tint = muted)
        Text(row.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.StartEllipsis)
    }
}

@Composable
private fun FileRow(row: TreeRow, file: DiffFile, isViewed: Boolean, comments: Int, onClick: () -> Unit) {
    val colors = PrimerTheme.colors.foreground
    val (icon, tint) = when (file.change) {
        FileChange.Added, FileChange.Copied -> Octicons.DiffAdded16 to colors.success
        FileChange.Deleted -> Octicons.DiffRemoved16 to colors.danger
        FileChange.Renamed -> Octicons.DiffRenamed16 to colors.muted
        FileChange.Modified, FileChange.Unchanged -> Octicons.DiffModified16 to colors.attention
    }
    TreeLine(row.depth, onClick) {
        Spacer(Modifier.width(16.dp))
        Octicon(icon, file.change.name, tint = tint)
        Text(
            row.name,
            Modifier.weight(1f),
            color = if (isViewed) colors.muted else colors.default,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
        if (comments > 0) IconText("$comments", Octicons.Comment16)
        if (isViewed) Octicon(Octicons.Check16, "Viewed", tint = colors.success)
    }
}

@Composable
private fun TreeLine(depth: Int, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 44.dp)
            // Deep folders would leave no room for names.
            .padding(start = 16.dp + 12.dp * depth.coerceAtMost(8), end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
