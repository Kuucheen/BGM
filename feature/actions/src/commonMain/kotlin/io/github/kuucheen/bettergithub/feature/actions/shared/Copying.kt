package io.github.kuucheen.bettergithub.feature.actions.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster

/** Puts text on the clipboard and says so. */
@Composable
fun rememberCopy(): (String) -> Unit {
    // The replacement, LocalClipboard, can't create entries in shared code yet.
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) {
        { text ->
            clipboard.setText(AnnotatedString(text))
            toaster.show("Copied")
        }
    }
}
