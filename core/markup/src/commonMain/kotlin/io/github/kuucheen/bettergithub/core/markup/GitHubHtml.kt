package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.markup.render.MarkupScope
import io.github.kuucheen.bettergithub.core.markup.render.SectionView
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlinx.coroutines.launch

/**
 * Shows HTML rendered by GitHub, such as `bodyHTML` or a README loaded with `ACCEPT_HTML`, as native text.
 *
 * [repo], [ref] and [path] (the folder of the document) resolve relative links and images.
 * With [onTaskToggle], task list checkboxes can be tapped; it receives the position of the checkbox in the document.
 * [compact] uses smaller type for previews. [pageUrl] is where github.com shows this text, which is offered for diagrams.
 *
 * Use [gitHubHtml] for long documents.
 */
@Composable
fun GitHubHtml(
    html: String,
    modifier: Modifier = Modifier,
    repo: RepoId? = null,
    ref: String? = null,
    path: String = "",
    compact: Boolean = false,
    onTaskToggle: ((index: Int, checked: Boolean) -> Unit)? = null,
    pageUrl: String? = null,
) {
    val document = rememberHtmlDocument(html, repo, ref, path)
    if (document == null) {
        // Keeps lists from composing far too many items while the text is being prepared.
        Spacer(modifier.fillMaxWidth().height(PLACEHOLDER_HEIGHT))
        return
    }
    val scope = rememberCoroutineScope()
    val requesters = remember(document) { document.sections.map { BringIntoViewRequester() } }
    val viewport = LocalWindowInfo.current.containerSize.height * VIEWPORT_SHARE
    MarkupScope(
        document, compact, pageUrl, onTaskToggle,
        // Asking for more than the heading brings it to the upper part of the screen.
        onAnchor = { scope.launch { requesters[it].bringIntoView(Rect(0f, 0f, 1f, viewport)) } },
    ) {
        Column(modifier) {
            document.sections.forEachIndexed { index, section -> SectionView(section, Modifier.bringIntoViewRequester(requesters[index])) }
        }
    }
}

/**
 * Adds a document from [rememberHtmlDocument] to a list, in pieces small enough to scroll smoothly.
 *
 * [onAnchorClick] receives the position, among the entries added here, that a link inside the document leads to. Scroll the
 * list there. The other parameters work as in [GitHubHtml].
 */
fun LazyListScope.gitHubHtml(
    document: HtmlDocument,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    compact: Boolean = false,
    onTaskToggle: ((index: Int, checked: Boolean) -> Unit)? = null,
    pageUrl: String? = null,
    onAnchorClick: (position: Int) -> Unit = {},
) {
    items(document.size, contentType = { document.sections[it].block::class }) { index ->
        MarkupScope(document, compact, pageUrl, onTaskToggle, onAnchorClick) {
            SectionView(document.sections[index], Modifier.padding(contentPadding))
        }
    }
}

private val PLACEHOLDER_HEIGHT = 160.dp
private const val VIEWPORT_SHARE = 0.7f
