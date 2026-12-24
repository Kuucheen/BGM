package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster

/** Copies a text and says so, for example `Copied the path`. */
@Composable
@Suppress("DEPRECATION")
fun rememberCopy(): (text: String, what: String) -> Unit {
    // LocalClipboard, the replacement, can't create entries in shared code yet.
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text, what ->
            clipboard.setText(AnnotatedString(text))
            toaster.show("Copied $what")
        }
    }
}
