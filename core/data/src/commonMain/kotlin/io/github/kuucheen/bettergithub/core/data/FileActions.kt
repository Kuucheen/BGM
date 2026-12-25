package io.github.kuucheen.bettergithub.core.data

private val RESERVED_IN_FILE_NAMES = Regex("""[\\/:*?"<>|\p{Cntrl}]""")

/** Names of files and artifacts are chosen by others, and must neither lead to another folder nor be invalid. */
internal fun safeFileName(name: String): String =
    name.replace(RESERVED_IN_FILE_NAMES, "_").trim().takeLast(MAX_NAME_LENGTH).takeUnless { it.all { char -> char == '.' } } ?: "download"

private const val MAX_NAME_LENGTH = 120

/** Things only the platform can do with files. */
interface FileActions {
    /**
     * Downloads [url] to the user's download folder and tells when that is done, for large files with a system notification.
     * GitHub's own addresses are requested with the current token, so this works for private files too.
     */
    fun download(url: String, fileName: String, accept: String? = null)

    /** Saves [bytes] to the user's download folder. Returns a message that can be shown to the user. */
    suspend fun save(bytes: ByteArray, fileName: String, mimeType: String = "application/octet-stream"): String
}
