package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlin.io.encoding.Base64
import kotlin.math.roundToInt
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSURL
import platform.UIKit.UIColor
import platform.UIKit.UIScrollViewContentInsetAdjustmentBehavior
import platform.UIKit.UIUserInterfaceStyle
import platform.WebKit.WKAudiovisualMediaTypeAll
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeLinkActivated
import platform.WebKit.WKNavigationTypeOther
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

@Composable
internal actual fun rememberPageView(isDark: Boolean, events: PageEvents): PageView? {
    val view = remember(isDark, events) { IosPageView(isDark, events) }
    DisposableEffect(view) { onDispose { view.close() } }
    return view.takeIf { it.isWorking }
}

/** Lives as long as the screen, so that scrolling the page out of sight doesn't load it again. */
@OptIn(ExperimentalForeignApi::class)
private class IosPageView(isDark: Boolean, private val events: PageEvents) : PageView {
    override var isWorking by mutableStateOf(true)
        private set

    private val scope = MainScope()
    private val client = PageClient(this)
    private val web = createWebView(isDark)
    private var page = ""
    private var address = ""
    private var crashes = 0

    /** The page can only look for something once it has been laid out. */
    private var isReady = false
    private val unansweredSearches = mutableListOf<String>()

    override fun show(page: String, address: String) {
        this.page = page
        this.address = address
        isReady = false
        web.loadHTMLString(page, NSURL.URLWithString(address))
    }

    override fun find(anchor: String) {
        if (isReady) call("goTo", anchor) else unansweredSearches.add(anchor)
    }

    /**
     * The browser itself is only as tall as the window and stays there while the rest of the screen scrolls, because it would need
     * far too much memory to draw a long page as a whole. What it shows moves by the same amount.
     */
    @Composable
    override fun Content(height: Dp, modifier: Modifier) {
        val windowHeight = LocalWindowInfo.current.containerSize.height
        UIKitView(
            factory = { web },
            modifier = modifier.layout { measurable, constraints ->
                // Constraints can't hold the height of the longest pages, but layouts can have it.
                val pageHeight = height.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, minOf(windowHeight, pageHeight)))
                layout(constraints.maxWidth, pageHeight) {
                    val top = coordinates?.positionInWindow()?.y?.roundToInt() ?: 0
                    val position = (-top).coerceIn(0, pageHeight - placeable.height)
                    web.scrollView.contentOffset = CGPointMake(0.0, position / density.toDouble())
                    placeable.place(0, position)
                }
            },
            properties = UIKitInteropProperties(isNativeAccessibilityEnabled = true),
        )
    }

    fun close() {
        isWorking = false
        scope.cancel()
        web.stopLoading()
        // It would keep this object in memory otherwise.
        web.configuration.userContentController.removeScriptMessageHandlerForName(HANDLER)
    }

    fun receive(json: String) {
        val message = PageMessage.parse(json)
        when (message.type) {
            "file" -> scope.launch { showFile(message.url) }
            "height" -> {
                message.sendTo(events)
                isReady = true
                unansweredSearches.forEach { call("goTo", it) }
                unansweredSearches.clear()
            }
            else -> message.sendTo(events)
        }
    }

    fun open(url: String) = events.onOpen(url)

    /** iOS ends browsers in the background to get their memory, so this is no reason to give up on the first time. */
    fun onCrash() {
        if (++crashes <= MAX_CRASHES) show(page, address) else isWorking = false
    }

    /** Browsers block addresses only this app knows on pages with https, so the content itself becomes the address. */
    private suspend fun showFile(url: String) {
        val data = withContext(Dispatchers.Default) {
            val type = if (isSvg(url)) "image/svg+xml" else "image/png"
            events.loadFile(url)?.let { "data:$type;base64,${Base64.encode(it)}" }
        }
        if (data != null) call("showFile", url, data)
    }

    private fun call(function: String, vararg arguments: String) =
        web.evaluateJavaScript("app.$function(${arguments.joinToString { Json.encodeToString(it) }})", null)

    private fun createWebView(isDark: Boolean): WKWebView {
        val configuration = WKWebViewConfiguration().apply {
            userContentController.addScriptMessageHandler(client, HANDLER)
            websiteDataStore = WKWebsiteDataStore.nonPersistentDataStore()
            allowsInlineMediaPlayback = true
            mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeAll
            preferences.elementFullscreenEnabled = true
        }
        return WKWebView(CGRectZero.readValue(), configuration).apply {
            navigationDelegate = client
            // Decides what "prefers-color-scheme" is, which many images ask for.
            overrideUserInterfaceStyle = if (isDark) UIUserInterfaceStyle.UIUserInterfaceStyleDark else UIUserInterfaceStyle.UIUserInterfaceStyleLight
            // Until the page is there, the app shows through.
            opaque = false
            backgroundColor = UIColor.clearColor
            scrollView.backgroundColor = UIColor.clearColor
            scrollView.scrollEnabled = false
            scrollView.contentInsetAdjustmentBehavior = UIScrollViewContentInsetAdjustmentBehavior.UIScrollViewContentInsetAdjustmentNever
        }
    }

    private companion object {
        const val HANDLER = "app"
        const val MAX_CRASHES = 3
    }
}

private class PageClient(private val view: IosPageView) : NSObject(), WKScriptMessageHandlerProtocol, WKNavigationDelegateProtocol {
    /** Frames of others inside the page can send messages too. */
    override fun userContentController(userContentController: WKUserContentController, didReceiveScriptMessage: WKScriptMessage) {
        if (didReceiveScriptMessage.frameInfo.mainFrame) view.receive(didReceiveScriptMessage.body as String)
    }

    /** The page itself never leads anywhere else. Frames inside it, such as maps, may do so when somebody taps a link. */
    override fun webView(
        webView: WKWebView,
        decidePolicyForNavigationAction: WKNavigationAction,
        decisionHandler: (WKNavigationActionPolicy) -> Unit,
    ) {
        val action = decidePolicyForNavigationAction
        val staysInFrame = action.targetFrame?.mainFrame == false
        val isPage = action.navigationType == WKNavigationTypeOther && action.sourceFrame.mainFrame
        if (staysInFrame || isPage) return decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyAllow)
        if (action.navigationType == WKNavigationTypeLinkActivated) action.request.URL?.absoluteString?.let(view::open)
        decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    override fun webViewWebContentProcessDidTerminate(webView: WKWebView) = view.onCrash()
}
