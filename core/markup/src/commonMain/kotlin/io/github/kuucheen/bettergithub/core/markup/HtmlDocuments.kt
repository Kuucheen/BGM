package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * Reads [html] in the background, for showing it with [gitHubHtml]. Returns null until that is done, which short texts and
 * those shown before don't need. [repo], [ref] and [path] (the folder of the document) resolve relative links and images.
 */
@Composable
fun rememberHtmlDocument(html: String, repo: RepoId? = null, ref: String? = null, path: String = ""): HtmlDocument? {
    val web = koinInject<GitHubClient>().host.webUrl
    val key = remember(html, repo, ref, path, web) { DocumentKey(html, repo, ref, path, web) }
    val available = remember(key) { HtmlDocuments[key] ?: if (html.length <= SHORT_LENGTH) HtmlDocuments.add(key, key.parse()) else null }
    if (available != null) return available
    val parsed by produceState<HtmlDocument?>(null, key) {
        // Only what belongs to the current key may be shown.
        value = null
        value = HtmlDocuments.add(key, withContext(Dispatchers.Default) { key.parse() })
    }
    return parsed
}

private data class DocumentKey(val html: String, val repo: RepoId?, val ref: String?, val path: String, val web: String) {
    fun parse() = HtmlDocument.parse(html, LinkResolver(repo, ref, path, web))
}

/** Recently shown documents, so that comments have their size at once when they are scrolled back into view. */
private object HtmlDocuments {
    private val documents = LinkedHashMap<DocumentKey, HtmlDocument>()

    operator fun get(key: DocumentKey): HtmlDocument? = documents.remove(key)?.also { documents[key] = it }

    fun add(key: DocumentKey, document: HtmlDocument): HtmlDocument {
        documents[key] = document
        if (documents.size > MAX_DOCUMENTS) documents.remove(documents.keys.first())
        return document
    }

    private const val MAX_DOCUMENTS = 80
}

/** Parsing this much takes less time than drawing a frame. */
private const val SHORT_LENGTH = 1_500
