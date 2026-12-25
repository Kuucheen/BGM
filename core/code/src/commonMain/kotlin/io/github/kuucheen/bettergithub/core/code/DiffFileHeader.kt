package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.code.syntax.Languages
import io.github.kuucheen.bettergithub.core.designsystem.Checkbox
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.LinkText
import io.github.kuucheen.bettergithub.core.designsystem.NO_LIGATURES
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons

@Composable
internal fun DiffFileHeader(file: DiffFile, options: DiffFileOptions) = DisableSelection {
    val toggle = options.onToggleCollapsed
    Column(Modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted)) {
        Divider(color = PrimerTheme.colors.border.default)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f)
                    .then(if (toggle == null) Modifier else Modifier.clickable(onClickLabel = collapseLabel(options), onClick = toggle))
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (toggle != null) {
                    val chevron = if (options.collapsed) Octicons.ChevronRight16 else Octicons.ChevronDown16
                    Octicon(chevron, null, tint = PrimerTheme.colors.foreground.muted)
                }
                Octicon(file.change.icon(), file.change.name, tint = file.change.color())
                Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                    FilePath(file)
                    if (file.additions + file.deletions > 0) DiffStat(file.additions, file.deletions)
                }
            }
            if (options.viewed != null) ViewedCheckbox(options.viewed, options.onViewedChange)
            if (options.onOpenFile != null) IconButton(Octicons.File16, "View file", options.onOpenFile, iconSize = 16.dp)
            else Spacer(Modifier.width(8.dp))
        }
        Divider(color = PrimerTheme.colors.border.default)
    }
}

private fun collapseLabel(options: DiffFileOptions) = if (options.collapsed) "Expand file" else "Collapse file"

@Composable
private fun FilePath(file: DiffFile) {
    val style = PrimerTheme.typography.codeInline.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = NO_LIGATURES)
    val code = rememberCodeStyle()
    val columnWidth = code.columnWidth * (style.fontSize.value / code.text.fontSize.value)
    val previousPath = file.previousPath?.takeIf { it != file.path }
    BoxWithConstraints(Modifier.semantics { heading() }) {
        val columns = (maxWidth / columnWidth).toInt()
        Column {
            if (previousPath != null) {
                val text = "${shortenPath(previousPath, columns - 2)} →"
                Text(text, color = PrimerTheme.colors.foreground.muted, style = style, maxLines = 1)
            }
            Text(shortenPath(file.path, columns), color = PrimerTheme.colors.foreground.default, style = style, maxLines = 1)
        }
    }
}

/** Leaves out folders in the middle until the path has at most [maxLength] characters. The name of the file matters most. */
internal fun shortenPath(path: String, maxLength: Int): String {
    if (path.length <= maxLength) return path
    val parts = path.split('/')
    val name = parts.last()
    if (parts.size == 1 || name.length + 2 > maxLength) return shortenName(name, maxLength)
    var start = ""
    var end = "/$name"
    var first = 0
    var last = parts.size - 2
    // The folders next to the file say more than those at the root, so they come first.
    while (first <= last) {
        val fromEnd = "/${parts[last]}$end"
        val fromStart = "$start${parts[first]}/"
        when {
            start.length + 1 + fromEnd.length <= maxLength && (end.length <= start.length + name.length + 1 || first > 0) -> {
                end = fromEnd
                last--
            }
            fromStart.length + 1 + end.length <= maxLength -> {
                start = fromStart
                first++
            }
            else -> break
        }
    }
    return "$start…$end"
}

private fun shortenName(name: String, maxLength: Int): String {
    if (name.length <= maxLength) return name
    val end = (maxLength / 2).coerceAtLeast(1)
    return name.take((maxLength - end - 1).coerceAtLeast(1)) + "…" + name.takeLast(end)
}

@Composable
private fun ViewedCheckbox(viewed: Boolean, onChange: ((Boolean) -> Unit)?) {
    Row(
        modifier = Modifier.heightIn(min = 48.dp)
            .toggleable(viewed, enabled = onChange != null, role = Role.Checkbox) { onChange?.invoke(it) }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(viewed, onCheckedChange = null)
        Text("Viewed", color = PrimerTheme.colors.foreground.muted, style = PrimerTheme.typography.caption)
    }
}

private fun FileChange.icon(): ImageVector = when (this) {
    FileChange.Added, FileChange.Copied -> Octicons.DiffAdded16
    FileChange.Modified -> Octicons.DiffModified16
    FileChange.Deleted -> Octicons.DiffRemoved16
    FileChange.Renamed -> Octicons.DiffRenamed16
    FileChange.Unchanged -> Octicons.File16
}

@Composable
private fun FileChange.color(): Color = with(PrimerTheme.colors.foreground) {
    when (this@color) {
        FileChange.Added, FileChange.Copied -> success
        FileChange.Modified -> attention
        FileChange.Deleted -> danger
        FileChange.Renamed, FileChange.Unchanged -> muted
    }
}

private const val EMPTY_FILE_SHA = "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391"

/** What to show for files whose changes can't be shown as lines. */
internal fun DiffFile.messageInsteadOfLines(): String? = when {
    !patch.isNullOrEmpty() -> null
    additions + deletions > 0 -> "This diff is too large to be shown."
    sha == EMPTY_FILE_SHA || change == FileChange.Added && patch != null -> "Empty file."
    change == FileChange.Renamed -> "File renamed without changes."
    change == FileChange.Copied -> "File copied without changes."
    change == FileChange.Unchanged -> "The content of the file didn't change."
    // Such as a changed permission.
    change == FileChange.Modified && Languages.ofFile(path) != null -> "The content of the file didn't change."
    else -> "Binary file not shown."
}

@Composable
internal fun DiffMessage(message: String, onOpenFile: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, color = PrimerTheme.colors.foreground.muted, style = PrimerTheme.typography.bodyMedium)
        if (onOpenFile != null) LinkText("View file", onOpenFile)
    }
}
