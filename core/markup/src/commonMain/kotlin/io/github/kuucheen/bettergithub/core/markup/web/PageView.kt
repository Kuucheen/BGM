package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Shows a page from [buildPage] with the browser that is part of the system. It is as tall as its content and never scrolls itself. */
@Stable
internal interface PageView {
    /** False once the browser has crashed or if the device has none. */
    val isWorking: Boolean

    /** [address] is the GitHub server the content comes from. */
    fun show(page: String, address: String)

    /** Asks for the place of [anchor], which [PageEvents.onPlace] receives unless there is no such place. */
    fun find(anchor: String)

    /** [height] is what the page said last. */
    @Composable
    fun Content(height: Dp, modifier: Modifier)
}

/** What a page tells the app. Everything arrives on the main thread, and lengths are in dp. */
internal interface PageEvents {
    fun onHeight(height: Float)

    /** Something the reader wants to get to is [top] below the start of the page. */
    fun onPlace(top: Float)

    fun onOpen(url: String)

    fun onImage(url: String, description: String)

    fun onCopy(text: String)

    /** Loads an image that needs the account. Called on a background thread. */
    suspend fun loadFile(url: String): ByteArray?
}

/** Null on platforms that show pages with the app's own text instead. */
@Composable
internal expect fun rememberPageView(isDark: Boolean, events: PageEvents): PageView?
