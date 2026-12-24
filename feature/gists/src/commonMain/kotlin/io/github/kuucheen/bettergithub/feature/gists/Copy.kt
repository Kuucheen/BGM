package io.github.kuucheen.bettergithub.feature.gists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.ui.ScreenModel

/** Returns a function that copies a text and then shows a message. */
@Suppress("DEPRECATION") // Its replacement has no way yet to create an entry in shared code.
@Composable
internal fun rememberCopy(model: ScreenModel): (text: String, message: String) -> Unit {
    val clipboard = LocalClipboardManager.current
    return remember(clipboard, model) {
        { text, message ->
            clipboard.setText(AnnotatedString(text))
            model.showMessage(message)
        }
    }
}
