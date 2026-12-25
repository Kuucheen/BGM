package io.github.kuucheen.bettergithub.feature.pulls.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster

/** Copies a text and says so, for example `Copied the branch name`. */
@Suppress("DEPRECATION") // Its replacement has no way yet to create an entry in shared code.
@Composable
fun rememberCopy(): (text: String, what: String) -> Unit {
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text, what ->
            clipboard.setText(AnnotatedString(text))
            toaster.show("Copied $what")
        }
    }
}
