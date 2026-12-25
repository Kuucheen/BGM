package io.github.kuucheen.bettergithub.feature.discussions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster

/** Returns a function that copies a text and then shows a message. */
@Suppress("DEPRECATION") // Its replacement has no way yet to create an entry in shared code.
@Composable
internal fun rememberCopy(): (text: String, message: String) -> Unit {
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text, message ->
            clipboard.setText(AnnotatedString(text))
            toaster.show(message)
        }
    }
}
