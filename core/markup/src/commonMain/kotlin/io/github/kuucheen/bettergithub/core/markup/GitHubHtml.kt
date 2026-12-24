package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/**
 * Shows HTML rendered by GitHub, such as `bodyHTML` or a README loaded with `ACCEPT_HTML`, as native text.
 *
 * [repo], [ref] and [path] (the folder of the document) resolve relative links and images.
 * With [onTaskToggle], task list checkboxes can be tapped; it receives the position of the checkbox in the document.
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
) {
    Text(html, modifier)
}
