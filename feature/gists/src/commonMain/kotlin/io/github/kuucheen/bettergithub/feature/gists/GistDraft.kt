package io.github.kuucheen.bettergithub.feature.gists

import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** A file in the editor. [savedName] and [savedContent] are what is on GitHub, or null for a new file. */
@Serializable
data class DraftFile(
    val key: Int,
    val name: String = "",
    val content: String = "",
    val savedName: String? = null,
    val savedContent: String? = null,
    /** False for images and other files that can only be renamed or removed here. */
    val isText: Boolean = true,
) {
    val isNew get() = savedName == null
    val isChanged get() = isNew || name != savedName || (isText && content != savedContent)
}

/** A gist while it is written or edited. */
@Serializable
data class GistDraft(
    val description: String = "",
    val isPublic: Boolean = false,
    val files: List<DraftFile> = listOf(DraftFile(key = 0)),
    val savedDescription: String = "",
    /** Names of files on GitHub that the user removed. */
    val removed: Set<String> = emptySet(),
) {
    val isChanged
        get() = description != savedDescription || removed.isNotEmpty() ||
            files.any { it.isChanged && (it.name.isNotEmpty() || it.content.isNotEmpty()) }

    fun withNewFile() = copy(files = files + DraftFile(key = (files.maxOfOrNull { it.key } ?: 0) + 1))

    fun with(file: DraftFile) = copy(files = files.map { if (it.key == file.key) file else it })

    fun without(file: DraftFile) = copy(files = files - file, removed = removed + setOfNotNull(file.savedName))

    /** What is wrong with [file], in GitHub's words, or null when it can be saved. */
    fun problemWith(file: DraftFile): String? = when {
        file.name.isBlank() -> "Filename can't be empty"
        '/' in file.name -> "Filename can't contain slashes"
        isTaken(file.name.trim(), file) -> "Filename has already been taken"
        file.isText && file.content.isBlank() -> "Contents can't be empty"
        else -> null
    }

    /**
     * GitHub finds files by their old names, so a name is only free again after saving. Otherwise a file could end up in the
     * place of another one, whose contents would be lost.
     */
    private fun isTaken(name: String, file: DraftFile): Boolean =
        files.any { it.key != file.key && (it.name.trim() == name || it.savedName == name) } || (!file.isNew && name in removed)

    val isValid get() = files.isNotEmpty() && files.all { problemWith(it) == null }

    /** The body of `POST /gists`. */
    fun createBody(): JsonObject = jsonBody(
        "description" to description.trim(),
        "public" to isPublic,
        "files" to files.associate { it.name.trim() to mapOf("content" to it.content) },
    )

    /** The body of `PATCH /gists/{id}`, with only what changed. Files are addressed by their old name. */
    fun updateBody(): JsonObject {
        val changed = files.filter { it.isChanged }.associate { file ->
            val name = file.name.trim()
            val fields = jsonBody(
                "filename" to name.takeIf { file.savedName != null && it != file.savedName },
                "content" to file.content.takeIf { file.isText && it != file.savedContent },
            )
            (file.savedName ?: name) to fields
        }
        // A new file can take the place of a removed one.
        val deleted = (removed - changed.keys).associateWith { JsonNull }
        return jsonBody("description" to description.trim(), "files" to deleted + changed)
    }
}

internal fun GistDetails.toDraft() = GistDraft(
    description = description.orEmpty(),
    savedDescription = description.orEmpty(),
    isPublic = isPublic,
    files = files.mapIndexed { index, file ->
        val text = file.text?.takeUnless { file.isTruncated }
        DraftFile(index, file.name, text.orEmpty(), file.name, text, isText = text != null)
    },
)
