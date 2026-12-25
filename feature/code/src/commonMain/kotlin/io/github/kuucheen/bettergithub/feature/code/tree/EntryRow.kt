package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonText
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Submodule
import io.github.kuucheen.bettergithub.core.ui.rememberCopy

/** A file or folder. The line below its name says what the last commit that touched it was about. */
@Composable
fun EntryRow(folder: Folder, entry: FolderEntry, lastChange: LastChange?, onClick: () -> Unit) {
    val muted = PrimerTheme.colors.foreground.muted
    ActionMenu(entryMenu(folder, entry)) { openMenu ->
        ActionListItem(onClick = onClick, onLongClick = openMenu, leading = { EntryIcon(entry.kind) }) {
            Text(
                if (entry.submoduleCommit == null) entry.name else "${entry.name} @ ${entry.submoduleCommit.take(7)}",
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            // The height is fixed so that rows don't jump when the commit arrives.
            Row(Modifier.fillMaxWidth().height(18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (lastChange == null) {
                    SkeletonText(width = 180.dp)
                } else {
                    Text(
                        lastChange.headline,
                        Modifier.weight(1f),
                        style = PrimerTheme.typography.caption,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(lastChange.date.shortRelativeTime(), style = PrimerTheme.typography.caption, color = muted)
                }
            }
        }
    }
}

@Composable
private fun EntryIcon(kind: EntryKind) {
    val colors = PrimerTheme.colors
    when (kind) {
        EntryKind.Folder -> Octicon(Octicons.FileDirectoryFill16, "Folder", tint = colors.component.treeFolderIcon)
        EntryKind.Submodule -> Octicon(Octicons.FileSubmodule16, "Submodule", tint = colors.component.treeFolderIcon)
        EntryKind.Symlink -> Octicon(Octicons.FileSymlinkFile16, "Symbolic link", tint = colors.foreground.muted)
        EntryKind.File -> Octicon(Octicons.File16, "File", tint = colors.foreground.muted)
    }
}

@Composable
private fun entryMenu(folder: Folder, entry: FolderEntry): List<MenuItem> {
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val repo = folder.location.repo
    val permalink = when (entry.kind) {
        EntryKind.Folder -> Route.Tree(repo, folder.commit, entry.path)
        else -> Route.File(repo, folder.commit, entry.path)
    }
    return listOf(
        MenuItem("History", Octicons.History16) { navigator.navigate(Route.Commits(repo, folder.location.ref, entry.path)) },
        MenuItem("Copy path", Octicons.Copy16, startsGroup = true) { copy(entry.path, "Copied the path") },
        MenuItem("Copy permalink", Octicons.Link16) { navigator.webUrl(permalink)?.let { copy(it, "Copied the permalink") } },
    )
}
