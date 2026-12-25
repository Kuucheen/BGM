package io.github.kuucheen.bettergithub.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.designsystem.Toaster

/** Puts text on the clipboard and says so. */
@Suppress("DEPRECATION") // Its replacement has no way yet to create an entry in shared code.
class Copy internal constructor(private val clipboard: ClipboardManager, private val toaster: Toaster) {
    operator fun invoke(text: String, message: String = "Copied") {
        clipboard.setText(AnnotatedString(text))
        toaster.show(message)
    }
}

@Suppress("DEPRECATION")
@Composable
fun rememberCopy(): Copy {
    val clipboard = LocalClipboardManager.current
    val toaster = LocalToaster.current
    return remember(clipboard, toaster) { Copy(clipboard, toaster) }
}
