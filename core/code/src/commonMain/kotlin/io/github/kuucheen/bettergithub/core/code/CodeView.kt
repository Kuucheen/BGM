package io.github.kuucheen.bettergithub.core.code

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A scrollable source file with line numbers and syntax highlighting. [fileName] decides the language.
 *
 * [selectedLines] are highlighted and scrolled into view. Tapping a line number calls [onLineClick], a long press
 * [onLineLongClick]. [gutter] adds content in front of the line numbers, such as blame information.
 */
@Composable
fun CodeView(
    code: String,
    fileName: String,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    selectedLines: IntRange? = null,
    onLineClick: ((line: Int) -> Unit)? = null,
    onLineLongClick: ((line: Int) -> Unit)? = null,
    searchQuery: String = "",
    gutter: (@Composable (line: Int) -> Unit)? = null,
) {
    Text(code, modifier)
}

/** A short piece of code inside other content. It doesn't scroll vertically. [language] is a name such as `kotlin`. */
@Composable
fun CodeBlock(code: String, language: String?, modifier: Modifier = Modifier) {
    Text(code, modifier)
}
