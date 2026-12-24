package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.markup.HtmlDocument
import io.github.kuucheen.bettergithub.core.markup.html.Align
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator

/** What the parts of a document need to know about the whole. */
@Immutable
internal data class Markup(
    val document: HtmlDocument,
    /** Running text. Headings and code are sized relative to it. */
    val text: TextStyle,
    val isCompact: Boolean,
    val actions: MarkupActions,
    /** How text is aligned that doesn't say so itself. */
    val align: Align = Align.Start,
) {
    fun gap(value: Int): Dp = (if (isCompact) value * COMPACT_GAPS else value.toFloat()).dp

    private companion object {
        const val COMPACT_GAPS = 0.7f
    }
}

@Immutable
internal class MarkupActions(
    /** Takes absolute addresses and `#name`. */
    val openLink: (String) -> Unit,
    val showImage: (InlineImage) -> Unit,
    val toggleTask: ((index: Int, checked: Boolean) -> Unit)?,
    /** Shows the page this document is from, for the parts only a browser can draw. Null if the page isn't known. */
    val openPage: (() -> Unit)?,
)

internal val LocalMarkup = compositionLocalOf<Markup> { error("Not inside a document") }

/** Prepares everything for drawing blocks of [document]. [onAnchor] receives the section a link inside the document leads to. */
@Composable
internal fun MarkupScope(
    document: HtmlDocument,
    isCompact: Boolean,
    pageUrl: String?,
    onTaskToggle: ((index: Int, checked: Boolean) -> Unit)?,
    onAnchor: (position: Int) -> Unit,
    content: @Composable () -> Unit,
) {
    val navigator = LocalNavigator.current
    var shownImage by remember { mutableStateOf<InlineImage?>(null) }
    val currentToggle by rememberUpdatedState(onTaskToggle)
    val currentAnchor by rememberUpdatedState(onAnchor)
    val canToggle = onTaskToggle != null
    val page = pageUrl ?: document.pageUrl
    val actions = remember(document, navigator, canToggle, page) {
        MarkupActions(
            openLink = { href ->
                if (href.startsWith("#")) document.positionOf(href)?.let { currentAnchor(it) } else navigator.openUrl(href)
            },
            showImage = { shownImage = it },
            toggleTask = if (canToggle) { index, checked -> currentToggle?.invoke(index, checked) } else null,
            openPage = page?.let { { navigator.openInBrowser(it) } },
        )
    }
    val typography = PrimerTheme.typography
    val color = PrimerTheme.colors.foreground.default
    val text = remember(typography, isCompact, color) {
        (if (isCompact) typography.bodyMedium else typography.bodyLarge)
            .copy(color = color, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))
    }
    CompositionLocalProvider(LocalMarkup provides Markup(document, text, isCompact, actions)) {
        // Previews are usually part of a larger tap target, which selecting would get in the way of.
        if (isCompact) content() else SelectionContainer(content = content)
    }
    shownImage?.let { ImageViewer(it, document, onDismiss = { shownImage = null }) }
}

internal fun Align.toTextAlign(): TextAlign = when (this) {
    Align.Start -> TextAlign.Start
    Align.Center -> TextAlign.Center
    Align.End -> TextAlign.End
}
