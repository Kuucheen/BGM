package io.github.kuucheen.bettergithub.feature.code.push

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileAddition
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileChanges
import io.github.kuucheen.bettergithub.core.network.graphql.type.FileDeletion
import kotlin.io.encoding.Base64

/** One changed file of a new commit. */
class FileEdit(
    val path: String,
    /** Null deletes the file. */
    val content: ByteArray?,
    /** Where the file was before, if it moved. */
    val previousPath: String? = null,
    /** The hash of the content the change is based on, to notice what other people did in the meantime. */
    val basedOn: String? = null,
)

/** Files with the hash they must have for the edit not to undo what somebody else did. Those without one must not exist. */
fun FileEdit.expectedFiles(): List<Pair<String, String?>> = buildList {
    if (basedOn != null || content != null) add((previousPath ?: path) to basedOn)
    if (previousPath != null && previousPath != path) add(path to null)
}

fun List<FileEdit>.toFileChanges(): FileChanges {
    val additions = mapNotNull { edit -> edit.content?.let { FileAddition(contents = Base64.encode(it), path = edit.path) } }
    val removed = mapNotNull { edit -> if (edit.content == null) edit.path else edit.previousPath.takeIf { it != edit.path } }
    return FileChanges(
        additions = Optional.present(additions),
        deletions = Optional.present(removed.map { FileDeletion(path = it) }),
    )
}

/** The message GitHub suggests when nobody writes one. */
fun suggestMessage(edits: List<FileEdit>): String {
    val edit = edits.singleOrNull() ?: return "Add files via upload"
    val name = edit.path.substringAfterLast('/')
    return when {
        edit.content == null -> "Delete ${edit.path}"
        edit.previousPath != null && edit.previousPath != edit.path -> "Rename ${edit.previousPath.substringAfterLast('/')} to $name"
        edit.basedOn == null -> "Create $name"
        else -> "Update $name"
    }
}
