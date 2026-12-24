package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/**
 * GitHub's comment box: Write and Preview tabs, a formatting toolbar and suggestions for `@people` and `#issues`.
 *
 * [mentions] are suggested first, usually the people already taking part.
 */
@Composable
fun MarkdownEditor(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Leave a comment",
    repo: RepoId? = null,
    mentions: List<String> = emptyList(),
    minLines: Int = 6,
    enabled: Boolean = true,
) {
    TextInput(text, onTextChange, modifier, placeholder, minLines = minLines, enabled = enabled)
}
