package io.github.kuucheen.bettergithub.feature.repo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import io.github.kuucheen.bettergithub.core.designsystem.LocalToaster
import io.github.kuucheen.bettergithub.core.network.Cached
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun <T, R> Flow<Cached<T>>.mapValue(transform: suspend (T) -> R): Flow<Cached<R>> =
    map { Cached(transform(it.value), it.isFresh) }

/** Puts text on the clipboard and says so. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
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
