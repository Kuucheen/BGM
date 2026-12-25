package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.material3.Text
import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.Submodule
import io.github.kuucheen.bettergithub.feature.code.graphql.FileContentQuery
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.toSummary
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.contentsPath

sealed interface FileBody {
    data class Text(val text: String) : FileBody

    /** Text that GitHub leaves out of its first answer because of its size. */
    data object LongText : FileBody

    data object Binary : FileBody

    data class Symlink(val target: String) : FileBody

    /** Stands in for a file kept in Git Large File Storage. */
    data class LfsPointer(val size: Long) : FileBody

    data class Submodule(val url: String, val commit: String?) : FileBody

    /** A folder, which is where symbolic links may lead. */
    data object Folder : FileBody
}

/** A file at one commit. */
@Immutable
data class FileContent(
    val location: Location,
    val defaultBranch: String?,
    val commit: String,
    /** The hash of the content. */
    val blob: String?,
    val size: Long,
    val language: String?,
    val lastCommit: CommitSummary?,
    val body: FileBody,
) {
    val name: String get() = location.name
    val ref: String? get() = location.ref ?: defaultBranch

    /**
     * False when GitHub translated the text from another encoding, or could not read parts of it.
     * Writing it back would then change characters nobody touched.
     */
    val isUtf8: Boolean get() = (body as? FileBody.Text)?.text?.encodeToByteArray()?.size?.toLong() == size
    val kind: FileKind get() = if (body is FileBody.Text || body == FileBody.Binary) fileKind(name) else FileKind.Source
}

private const val MODE_SYMLINK = 40960
private const val LFS_HEADER = "version https://git-lfs.github.com/spec/"

fun FileContentQuery.Data.toFileContent(location: Location): FileContent {
    val repository = repository ?: throw GitHubException.NotFound()
    val commit = repository.`object`?.onCommit ?: throw GitHubException.NotFound("There is no branch, tag or commit named ${location.ref}.")
    val file = commit.file ?: throw GitHubException.NotFound("${location.path} doesn't exist in this version of the repository.")
    val blob = file.`object`?.onBlob
    val text = blob?.text
    val submodule = file.submodule
    return FileContent(
        location = location,
        defaultBranch = repository.defaultBranchRef?.name,
        commit = commit.oid,
        blob = blob?.oid,
        size = blob?.byteSize?.toLong() ?: 0,
        language = file.language?.name,
        lastCommit = commit.history.nodes?.firstOrNull()?.commitRow?.toSummary(),
        body = when {
            submodule != null -> FileBody.Submodule(submodule.gitUrl, submodule.subprojectCommitOid)
            blob == null -> FileBody.Folder
            file.mode == MODE_SYMLINK && text != null -> FileBody.Symlink(text)
            text != null && text.startsWith(LFS_HEADER) -> FileBody.LfsPointer(lfsSize(text))
            blob.isBinary == true -> FileBody.Binary
            text == null || blob.isTruncated -> FileBody.LongText
            else -> FileBody.Text(text)
        },
    )
}

internal fun lfsSize(pointer: String): Long =
    pointer.lineSequence().firstOrNull { it.startsWith("size ") }?.substringAfter(' ')?.trim()?.toLongOrNull() ?: 0

/** Longer files make phones stutter and are offered as a download. */
private const val LONGEST_TEXT = 4_000_000L

/** Loads the text of a file that was too long for GitHub's first answer. */
suspend fun FileContent.withLongText(github: GitHubClient): FileContent {
    if (body != FileBody.LongText || size > LONGEST_TEXT) return this
    return copy(body = FileBody.Text(github.getText(location.contentsPath(), "ref" to commit)))
}

/** Follows a symbolic link in [folder]. Returns null when it leaves the repository. */
fun resolveSymlink(folder: String, target: String): String? {
    if (target.startsWith("/")) return null
    val parts = folder.split('/').filterTo(mutableListOf()) { it.isNotEmpty() }
    for (part in target.trim().split('/')) {
        when (part) {
            "", "." -> Unit
            ".." -> parts.removeLastOrNull() ?: return null
            else -> parts += part
        }
    }
    return parts.joinToString("/")
}
