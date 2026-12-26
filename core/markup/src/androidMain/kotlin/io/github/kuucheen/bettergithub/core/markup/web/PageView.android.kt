package io.github.kuucheen.bettergithub.core.markup.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Rect
import android.net.Uri
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import kotlin.math.roundToInt

@Composable
internal actual fun rememberPageFactory(): PageFactory? {
    val context = LocalContext.current
    // Devices without a browser are rare, but creating one fails there.
    return remember(context) { PageFactory { isDark -> runCatching { AndroidPageView(context, isDark) }.getOrNull() } }
}

private class AndroidPageView(context: Context, isDark: Boolean) : PageView() {
    private val activity = (context.findActivity() as? LifecycleOwner)?.lifecycle

    /** Pages outlive the screen they are on, but never the activity. */
    private val activityObserver = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_DESTROY) close() }

    private val web = createWebView(context, isDark)
    private var page: WebMessagePort? = null
    private var address = ""

    /** How far the page is scrolled, which only the list around it decides. */
    private var position = 0
    private val unansweredSearches = mutableListOf<String>()
    private val shifts = PageShifts(
        deliver = ::receive,
        goBack = { web.scrollTo(0, position) },
        wait = { action -> web.postDelayed(action, SCROLL_AHEAD_TIME) },
    )

    init {
        activity?.addObserver(activityObserver)
    }

    override fun load(page: String, address: String) {
        this.page = null
        this.address = address
        // GitHub's frames for diagrams only work on its own pages.
        web.loadDataWithBaseURL(address, page, "text/html", "utf-8", null)
    }

    override fun find(anchor: String) {
        page?.postMessage(WebMessage(anchor)) ?: unansweredSearches.add(anchor)
    }

    /**
     * The browser itself is only as tall as the window and stays there while the rest of the screen scrolls, because it would need
     * far too much memory to draw a long page as a whole. What it shows moves by the same amount.
     */
    @Composable
    override fun Content(height: Dp, modifier: Modifier) {
        val windowHeight = LocalWindowInfo.current.containerSize.height
        AndroidView(
            factory = {
                (web.parent as? ViewGroup)?.removeView(web)
                web
            },
            modifier = modifier.layout { measurable, constraints ->
                // Constraints can't hold the height of the longest pages, but layouts can have it.
                val pageHeight = height.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, minOf(windowHeight, pageHeight)))
                layout(constraints.maxWidth, pageHeight) {
                    val top = coordinates?.positionInWindow()?.y?.roundToInt() ?: 0
                    position = (-top).coerceIn(0, pageHeight - placeable.height)
                    web.scrollTo(0, position + shifts.ahead)
                    placeable.place(0, position)
                }
                // Before its first picture has the right size, the browser would cover everything else in the list.
            }.clipToBounds(),
        )
    }

    override fun pause() = web.onPause()

    override fun resume() = web.onResume()

    override fun onClose() {
        activity?.removeObserver(activityObserver)
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(context: Context, isDark: Boolean): WebView {
        // The theme decides what "prefers-color-scheme" is, which many images ask for.
        val theme = if (isDark) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar
        return StillWebView(ContextThemeWrapper(context, theme)).apply {
            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            // Until the page is there, the app shows through.
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            settings.apply {
                // Only for the app's own script, see contentPolicy().
                javaScriptEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                setGeolocationEnabled(false)
                setSupportZoom(false)
            }
            CookieManager.getInstance().setAcceptCookie(false)
            setOnScrollChangeListener { _, _, y, _, _ -> if (y != position + shifts.ahead) shifts.onScroll(y - position) }
            webViewClient = PageClient()
            webChromeClient = FullscreenClient(context)
        }
    }

    private fun onMessage(message: PageMessage) {
        if (message.type != "height") return receive(message)
        shifts.add(message, distance = message.shift * web.resources.displayMetrics.density, scrolled = web.scrollY - position)
    }

    private fun connect(view: WebView) {
        val (here, there) = view.createWebMessageChannel()
        here.setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(port: WebMessagePort, message: WebMessage) {
                if (port === page) message.data?.let { onMessage(PageMessage.parse(it)) }
            }
        })
        page = here
        view.postWebMessage(WebMessage("connect", arrayOf(there)), Uri.parse(address))
        unansweredSearches.forEach { here.postMessage(WebMessage(it)) }
        unansweredSearches.clear()
    }

    private inner class PageClient : WebViewClient() {
        override fun onPageCommitVisible(view: WebView, url: String) = connect(view)

        /** The page itself never leads anywhere else. Frames inside it, such as maps, may do so when somebody taps a link. */
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (request.isForMainFrame && request.hasGesture()) events?.onOpen(request.url.toString())
            return request.isForMainFrame
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.url.host != REPO_FILE_HOST) return null
            val address = Uri.decode(request.url.encodedQuery.orEmpty())
            val bytes = runBlocking { events?.loadFile(address) } ?: return notFound()
            return WebResourceResponse(mimeType(address), null, ByteArrayInputStream(bytes))
        }

        /** Without this the whole app would close together with the browser. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            close()
            return true
        }
    }
}

/**
 * Since Android 16 QPR2 browsers ask to be scrolled to every link that is tapped, images included. Compose doesn't take into account
 * how far the page is scrolled already, so the list would run away to a place far below. What is tapped is on the screen anyway.
 */
private class StillWebView(context: Context) : WebView(context) {
    override fun requestRectangleOnScreen(rectangle: Rect?, immediate: Boolean): Boolean = false

    override fun requestRectangleOnScreen(rectangle: Rect, immediate: Boolean, source: Int): Boolean = false
}

/** Far longer than the page needs to scroll, but short enough to go unnoticed. */
private const val SCROLL_AHEAD_TIME = 150L

private fun notFound() = WebResourceResponse("text/plain", null, 404, "Not Found", emptyMap(), ByteArrayInputStream(ByteArray(0)))

private fun mimeType(address: String): String = if (isSvg(address)) "image/svg+xml" else "image/*"
