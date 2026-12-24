package io.github.kuucheen.bettergithub.feature.code.tree

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.Blob
import io.github.kuucheen.bettergithub.core.network.graphql.type.Submodule
import io.github.kuucheen.bettergithub.feature.code.graphql.FolderQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.fragment.FolderEntries
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.toSummary
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.joinPath
import kotlin.time.Instant

enum class EntryKind { Folder, Submodule, Symlink, File }

@Immutable
data class FolderEntry(
    val name: String,
    val path: String,
    val kind: EntryKind,
    val size: Long = 0,
    val submoduleUrl: String? = null,
    val submoduleCommit: String? = null,
)

/** The state of a folder at one commit. */
@Immutable
data class Folder(
    val location: Location,
    val defaultBranch: String?,
    /** The hash of the commit, empty in a repository without any. */
    val commit: String,
    val lastCommit: CommitSummary?,
    val entries: List<FolderEntry>,
    /** Links can call something a folder that is a file. */
    val isFile: Boolean = false,
) {
    val isEmptyRepository: Boolean get() = commit.isEmpty()

    /** The branch, tag or commit on screen, with a name even for the default branch. */
    val ref: String? get() = location.ref ?: defaultBranch
}

@Immutable
data class LastChange(val headline: String, val date: Instant)

/** A README rendered by GitHub. In the root it may come from `.github` or `docs`. */
@Immutable
data class Readme(val path: String, val html: String)

private const val MODE_SYMLINK = 40960

fun FolderQuery.Data.toFolder(location: Location): Folder {
    val repository = repository ?: throw GitHubException.NotFound()
    val defaultBranch = repository.defaultBranchRef?.name
    if (repository.isEmpty) return Folder(location, defaultBranch, commit = "", lastCommit = null, entries = emptyList())
    val commit = repository.commit?.onCommit ?: throw GitHubException.NotFound("There is no branch, tag or commit named ${location.ref}.")
    val tree = repository.tree ?: throw GitHubException.NotFound("${location.path} doesn't exist in this version of the repository.")
    return Folder(
        location = location,
        defaultBranch = defaultBranch,
        commit = commit.oid,
        lastCommit = commit.history.nodes?.firstOrNull()?.commitRow?.toSummary(),
        entries = tree.folderEntries?.entries.orEmpty().map { it.toEntry(location.path) }.foldersFirst(),
        isFile = tree.__typename == "Blob",
    )
}

private fun FolderEntries.Entry.toEntry(folder: String) = FolderEntry(
    name = name,
    path = joinPath(folder, name),
    kind = when {
        type == "tree" -> EntryKind.Folder
        type == "commit" -> EntryKind.Submodule
        mode == MODE_SYMLINK -> EntryKind.Symlink
        else -> EntryKind.File
    },
    size = size.toLong(),
    submoduleUrl = submodule?.gitUrl,
    submoduleCommit = submodule?.subprojectCommitOid,
)

private fun List<FolderEntry>.foldersFirst() = sortedBy { it.kind != EntryKind.Folder && it.kind != EntryKind.Submodule }
