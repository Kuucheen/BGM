package io.github.kuucheen.bettergithub.core.data

/** Things only the platform can do with files. */
interface FileActions {
    /**
     * Downloads [url] to the user's download folder and shows the progress as a system notification.
     * GitHub's own addresses are requested with the current token, so this works for private files too.
     */
    fun download(url: String, fileName: String, accept: String? = null)

    /** Saves [bytes] to the user's download folder. Returns a message that can be shown to the user. */
    suspend fun save(bytes: ByteArray, fileName: String, mimeType: String = "application/octet-stream"): String
}
