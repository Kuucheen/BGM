package io.github.kuucheen.bettergithub.core.markup.html

import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** A file in a repository. */
internal data class RepoFile(val repo: RepoId, val ref: String, val path: String)

/**
 * Turns the addresses found in a document into absolute ones.
 *
 * [folder] is the folder of the document inside [repo], and [webUrl] the address of the GitHub instance.
 */
internal class LinkResolver(
    private val repo: RepoId? = null,
    ref: String? = null,
    folder: String = "",
    private val webUrl: String = "https://github.com",
) {
    private val ref = ref ?: "HEAD"
    private val folder = folder.split('/').filter { it.isNotEmpty() }

    /** An absolute address, or `#name` for a link into the document. */
    fun link(href: String): String {
        val address = href.trim()
        return when {
            address.startsWith("#") -> "#" + anchorName(address)
            else -> absolute(address) ?: repo?.let { repoLink(it, address) } ?: "$webUrl/${address.trimStart('/')}"
        }
    }

    fun image(src: String): String {
        val address = src.trim()
        absolute(address)?.let { return rawFileUrl(it) }
        val repo = repo ?: return "$webUrl/${address.trimStart('/')}"
        val file = pathInRepo(address.substringBefore('#').substringBefore('?'))
        return "$RAW_HOST/$repo/$ref/$file"
    }

    /** The file behind an address from [image], if it is in the repository of the document. */
    fun repoFile(url: String): RepoFile? {
        val repo = repo ?: return null
        val path = url.removePrefix("$RAW_HOST/$repo/$ref/")
        return if (path == url) null else RepoFile(repo, ref, path)
    }

    /** The page of the folder the document is in. */
    fun folderUrl(): String? = repo?.let { "$webUrl/$it/tree/$ref/${folder.joinToString("/")}".trimEnd('/') }

    private fun absolute(address: String): String? = when {
        address.startsWith("//") -> "https:$address"
        SCHEME.containsMatchIn(address) -> address
        else -> null
    }

    private fun repoLink(repo: RepoId, address: String): String {
        val end = address.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) address.length else it }
        val path = address.substring(0, end)
        val file = pathInRepo(path)
        val kind = if (path.endsWith("/") || looksLikeFolder(file)) "tree" else "blob"
        return "$webUrl/$repo/$kind/$ref/$file".trimEnd('/') + address.substring(end)
    }

    /** GitHub resolves paths that start with a slash from the top of the repository. */
    private fun pathInRepo(path: String): String {
        val segments = if (path.startsWith("/")) mutableListOf() else folder.toMutableList()
        path.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> segments.removeLastOrNull()
                else -> segments += segment
            }
        }
        return segments.joinToString("/")
    }

    /** `docs/guides` is probably a folder, `LICENSE`, `Makefile` and `.gitignore` aren't. */
    private fun looksLikeFolder(path: String): Boolean {
        val name = path.substringAfterLast('/')
        return name.isEmpty() || ('.' !in name && name.none { it.isUpperCase() })
    }

    /** Pages that show an image in the repository are not images themselves, but have a raw version. */
    private fun rawFileUrl(url: String): String {
        val match = FILE_PAGE.matchEntire(url) ?: return url
        val (host, repository, path) = match.destructured
        return if (host == "github.com") "$RAW_HOST/$repository/$path" else url
    }

    companion object {
        const val RAW_HOST = "https://raw.githubusercontent.com"
        private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
        private val FILE_PAGE = Regex("""https?://([^/]+)/([^/]+/[^/]+)/(?:blob|raw)/([^?#]+)(?:[?#].*)?""")

        /** GitHub prefixes the ids of user content, but not the links to them. */
        fun anchorName(id: String): String = decodePercent(id.removePrefix("#")).removePrefix("user-content-").lowercase()

        private fun decodePercent(text: String): String {
            if ('%' !in text) return text
            return PERCENT_CODES.replace(text) { codes ->
                codes.value.split('%').drop(1).map { it.toInt(16).toByte() }.toByteArray().decodeToString()
            }
        }

        private val PERCENT_CODES = Regex("(?:%[0-9a-fA-F]{2})+")
    }
}
