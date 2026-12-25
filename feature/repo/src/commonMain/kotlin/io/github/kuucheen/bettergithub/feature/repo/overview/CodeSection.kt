package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.AvatarStack
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.core.ui.icon
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RootFolderQuery

private const val COLLAPSED_FILES = 10

/** Folders with more entries open on their own screen, where only the visible rows cost anything. */
private const val MAX_INLINE_FILES = 150

/** The branch menu, the last commit and the files of the root folder. */
@Composable
internal fun CodeSection(repository: RepoOverviewQuery.Repository, ref: RepoRef?, model: RepoModel, canWrite: Boolean) {
    val folder = model.folder(ref)
    val state by folder.state.collectAsStateWithLifecycle()
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), Arrangement.spacedBy(12.dp)) {
        CodeBar(repository, ref, model, canWrite)
        BorderBox {
            when (val current = state) {
                LoadState.Loading -> SkeletonList(rows = 5, avatar = false)
                is LoadState.Failed -> ErrorState(current.error, folder::refresh)
                is LoadState.Loaded -> {
                    LatestCommit(repository.id(), ref, current.value)
                    FileList(repository.id(), ref, current.value)
                }
            }
        }
    }
}

@Composable
private fun CodeBar(repository: RepoOverviewQuery.Repository, ref: RepoRef?, model: RepoModel, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    val repo = repository.id()
    val defaultBranch = repository.defaultBranchRef?.name
    val shown = ref ?: defaultBranch?.let { RepoRef(it) }
    var picking by remember { mutableStateOf(false) }
    var cloning by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Button(
                shown?.name ?: "HEAD",
                { picking = true },
                leadingIcon = if (shown?.isTag == true) Octicons.Tag16 else Octicons.GitBranch16,
                trailingIcon = Octicons.TriangleDown16,
            )
        }
        IconButton(
            Octicons.Search16, "Go to file", { navigator.navigate(Route.FindFile(repo, ref?.name)) }, bordered = true, iconSize = 16.dp,
        )
        if (canWrite && shown?.isTag != true) AddFileButton(repository, shown?.name)
        Button(
            "Code",
            { cloning = true },
            variant = ButtonVariant.Primary,
            leadingIcon = Octicons.Code16,
            trailingIcon = Octicons.TriangleDown16,
        )
    }
    if (picking) {
        RefPicker(
            repo = repo,
            current = shown,
            defaultBranch = defaultBranch,
            onPick = {
                model.show(it.takeIf { it.isTag || it.name != defaultBranch })
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
    if (cloning) CloneSheet(repository, onDownloadZip = { model.downloadZip(shown?.name ?: "HEAD") }, onDismiss = { cloning = false })
}

@Composable
private fun AddFileButton(repository: RepoOverviewQuery.Repository, branch: String?) {
    val navigator = LocalNavigator.current
    ActionMenu(
        listOf(
            MenuItem(
                "Create new file", Octicons.FileAdded16,
            ) { navigator.navigate(Route.EditFile(repository.id(), branch, "", isNew = true)) },
            MenuItem("Upload files", Octicons.Upload16, description = "Opens in the browser") {
                navigator.openInBrowser("${repository.url}/upload/${branch?.encodePath() ?: "HEAD"}")
            },
        ),
    ) { open -> IconButton(Octicons.Plus16, "Add file", open, bordered = true, iconSize = 16.dp) }
}

@Composable
private fun LatestCommit(repo: RepoId, ref: RepoRef?, commit: RootFolderQuery.OnCommit) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors
    val authors = commit.authors.nodes.orEmpty().filterNotNull()
    Row(
        Modifier.fillMaxWidth().background(colors.background.muted).clickable { navigator.navigate(Route.Commit(repo, commit.oid)) }
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        AvatarStack(authors.map { it.avatarUrl }, size = 24.dp)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            val title = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(authorNames(authors, commit.authors.totalCount)) }
                append("  ")
                withStyle(SpanStyle(color = colors.foreground.muted)) { append(commit.messageHeadline) }
            }
            Text(title, style = PrimerTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                commit.statusCheckRollup?.state?.let { status ->
                    val check = status.toCheckState()
                    val (icon, tint) = check.icon()
                    Octicon(icon, "Checks: ${check.name}", tint = tint, size = 12.dp)
                }
                Text(commit.abbreviatedOid, style = PrimerTheme.typography.codeInline, color = colors.foreground.muted)
                Text(
                    "· ${commit.committedDate.relativeTime()}",
                    style = PrimerTheme.typography.caption,
                    color = colors.foreground.muted,
                    maxLines = 1,
                )
            }
        }
        Row(
            Modifier.clip(PrimerShape).clickable { navigator.navigate(Route.Commits(repo, ref?.name)) }.heightIn(min = 44.dp).padding(
                horizontal = 8.dp,
            ),
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            Octicon(Octicons.History16, "Commits", tint = colors.foreground.muted)
            Text(formatNumber(commit.history.totalCount), style = PrimerTheme.typography.button)
        }
    }
}

private fun authorNames(authors: List<RootFolderQuery.Node>, total: Int): String {
    val names = authors.map { it.user?.login ?: it.name ?: "Unknown" }
    return when {
        total <= 1 -> names.firstOrNull().orEmpty()
        total == 2 && names.size == 2 -> names.joinToString(" and ")
        else -> "${names.firstOrNull().orEmpty()} and ${total - 1} others"
    }
}

private fun StatusState.toCheckState(): CheckState = when (this) {
    StatusState.SUCCESS -> CheckState.Success
    StatusState.FAILURE, StatusState.ERROR -> CheckState.Failure
    else -> CheckState.Pending
}

@Composable
private fun FileList(repo: RepoId, ref: RepoRef?, commit: RootFolderQuery.OnCommit) {
    val navigator = LocalNavigator.current
    val entries = remember(commit) { commit.tree.entries.orEmpty().sortedBy { !it.isFolder } }
    var expanded by rememberSaveable { mutableStateOf(false) }
    // Hiding only one or two rows would not be worth a tap.
    val collapsed = !expanded && entries.size > COLLAPSED_FILES + 2
    val visible = if (collapsed) entries.take(COLLAPSED_FILES) else entries
    Column {
        visible.forEach { entry ->
            Divider()
            FileRow(entry) { navigator.open(repo, ref, entry) }
        }
        if (collapsed) {
            Divider()
            Box(
                Modifier.fillMaxWidth()
                    .clickable { if (entries.size <= MAX_INLINE_FILES) expanded = true else navigator.navigate(
                        Route.Tree(repo, ref?.name),
                    ) }
                    .heightIn(min = 44.dp),
                Alignment.Center,
            ) { Text("View all files", style = PrimerTheme.typography.button, color = PrimerTheme.colors.foreground.link) }
        }
    }
}

@Composable
private fun FileRow(entry: RootFolderQuery.Entry, onClick: () -> Unit) {
    val colors = PrimerTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        when (entry.kind) {
            EntryKind.Folder -> Octicon(Octicons.FileDirectoryFill16, "Folder", tint = colors.component.treeFolderIcon)
            EntryKind.Submodule -> Octicon(Octicons.FileSubmodule16, "Submodule", tint = colors.component.treeFolderIcon)
            EntryKind.Symlink -> Octicon(Octicons.FileSymlinkFile16, "Symlink", tint = colors.foreground.muted)
            EntryKind.File -> Octicon(Octicons.File16, "File", tint = colors.foreground.muted)
        }
        val submodule = entry.submodule?.subprojectCommitOid?.let { " @ ${it.take(7)}" }.orEmpty()
        Text(
            entry.name + submodule,
            color = if (submodule.isEmpty()) colors.foreground.default else colors.foreground.link,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}
