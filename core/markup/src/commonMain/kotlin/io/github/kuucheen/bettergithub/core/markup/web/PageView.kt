package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositeKeyHashCode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.concurrent.Volatile

/** Everything that decides what a page looks like. Pages with the same content are the same. */
internal data class PageContent(
    val html: String,
    val repo: RepoId?,
    val ref: String?,
    val path: String,
    val colors: PrimerColors,
    val isSmall: Boolean,
)

/** Shows a page from [buildPage] with the browser that is part of the system. It is as tall as its content and never scrolls itself. */
@Stable
internal abstract class PageView {
    /** False once the browser has crashed, and after [close]. */
    var isWorking by mutableStateOf(true)
        private set

    /** The content [show] was called with last. */
    var requested: PageContent? = null
        private set

    /** The content that is ready to be seen. */
    var visible by mutableStateOf<PageContent?>(null)
        private set

    /** Whoever shows the page at the moment. */
    @Volatile
    var events: PageEvents? = null

    /** Loads [page], which was built from [content]. [address] is the GitHub server the content comes from. */
    fun show(content: PageContent, page: String, address: String) {
        requested = content
        load(page, address)
    }

    /** Asks for the place of [anchor], which [PageEvents.onPlace] receives unless there is no such place. */
    abstract fun find(anchor: String)

    /** [height] is what the page said last. */
    @Composable
    abstract fun Content(height: Dp, modifier: Modifier)

    /** Stops videos and animations while nobody can see them. */
    abstract fun pause()

    abstract fun resume()

    fun close() {
        if (!isWorking) return
        isWorking = false
        onClose()
    }

    protected abstract fun load(page: String, address: String)

    protected abstract fun onClose()

    protected fun receive(message: PageMessage) {
        events?.let(message::sendTo)
        // Pages tell their height as soon as they are laid out.
        if (message.type == "height") visible = requested
    }
}

/** What a page tells the app. Everything arrives on the main thread, and lengths are in dp. */
internal interface PageEvents {
    /** What the reader is looking at moved down by [shift], because something above it changed its size. */
    fun onHeight(height: Float, shift: Float)

    /** An image or video turned out to have this size. */
    fun onImageSize(url: String, size: Size)

    /** Something the reader wants to get to is [top] below the start of the page. */
    fun onPlace(top: Float)

    fun onOpen(url: String)

    fun onImage(url: String, description: String)

    fun onCopy(text: String)

    /** Loads an image that needs the account. Called on a background thread. */
    suspend fun loadFile(url: String): ByteArray?
}

internal fun interface PageFactory {
    /** Null if the device has no browser. */
    fun create(isDark: Boolean): PageView?
}

/** Null on platforms that show pages with the app's own text instead. */
@Composable
internal expect fun rememberPageFactory(): PageFactory?

/** The page of this place on the screen. Null if there is no working browser. */
@Composable
internal fun rememberPageView(isDark: Boolean, events: PageEvents): PageView? {
    val factory = rememberPageFactory() ?: return null
    val keeper = viewModel(key = "page $currentCompositeKeyHashCode") { PageKeeper() }
    val page = remember(keeper, factory, isDark) { keeper.open(isDark, factory) } ?: return null
    DisposableEffect(keeper, page) {
        keeper.enter()
        onDispose { keeper.leave() }
    }
    DisposableEffect(page, events) {
        page.events = events
        onDispose { page.events = null }
    }
    return page.takeIf { it.isWorking }
}
