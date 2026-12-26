package io.github.kuucheen.bettergithub.core.markup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonBox
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import io.github.kuucheen.bettergithub.core.markup.render.ImageViewer
import io.github.kuucheen.bettergithub.core.markup.render.loadRepoFile
import io.github.kuucheen.bettergithub.core.markup.web.PageContent
import io.github.kuucheen.bettergithub.core.markup.web.PageEvents
import io.github.kuucheen.bettergithub.core.markup.web.PageParts
import io.github.kuucheen.bettergithub.core.markup.web.PageView
import io.github.kuucheen.bettergithub.core.markup.web.buildPage
import io.github.kuucheen.bettergithub.core.markup.web.rememberPageView
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Copy
import io.github.kuucheen.bettergithub.core.ui.ImageSizes
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

/**
 * A README or another long document that should look exactly like on github.com. READMEs are web pages at heart: people build them
 * from tables, floating images and animated drawings, which only a browser gets right. Where there is none, [document] is drawn
 * like a comment. Get one with [rememberReadme] and show it with [readme].
 */
@Stable
class Readme internal constructor(
    private val document: HtmlDocument,
    internal val page: PageView?,
    private val content: PageContent,
    internal val height: MutableFloatState,
    private val scrollTo: (position: Int) -> Unit,
    private val showStart: suspend () -> Unit,
    private val scope: CoroutineScope,
) {
    /** The headings in order, for a table of contents. */
    val headings: List<HtmlHeading> get() = document.headings

    /** How many entries [readme] adds to a list. */
    val size: Int get() = if (page == null) document.size else 1

    /** Scrolls to [heading]. */
    fun open(heading: HtmlHeading) {
        if (page == null) return scrollTo(heading.position)
        val anchor = heading.anchor ?: return
        scope.launch {
            // Only then the page knows where its headings are.
            showStart()
            page.find(anchor)
        }
    }

    internal fun addTo(list: LazyListScope) {
        if (page == null) return list.gitHubHtml(document, onAnchorClick = scrollTo)
        list.item(key = "readme page") {
            Box {
                page.Content(height.floatValue.dp, Modifier.fillMaxWidth())
                // Until then the browser shows nothing, or the document before this one.
                if (page.visible != content) ReadmePlaceholder(Modifier.matchParentSize().background(PrimerTheme.colors.background.default))
            }
        }
    }
}

/** Stands in for a README while it is loading. */
@Composable
fun ReadmePlaceholder(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
        SkeletonBox(Modifier.fillMaxWidth(0.5f).height(24.dp))
        listOf(1f, 0.95f, 0.8f, 1f, 0.9f, 0.4f).forEach { SkeletonBox(Modifier.fillMaxWidth(it).height(14.dp)) }
    }
}

/** Where in [list] a README is: behind the first [entriesBefore] entries or, if their number varies, before the last [entriesAfter]. */
class ReadmePlace(private val list: LazyListState, private val entriesBefore: Int? = null, private val entriesAfter: Int = 0) {
    internal suspend fun scrollTo(position: Int, offset: Int, size: Int) = list.animateScrollToItem(start(size) + position, offset)

    /** Makes sure that something of the document is on the screen. */
    internal suspend fun show(size: Int) {
        val start = start(size)
        if (list.layoutInfo.visibleItemsInfo.none { it.index in start..<start + size }) list.scrollToItem(start)
    }

    /**
     * Follows something that moved by [distance] inside the document. The next frame shows this together with the new height of the
     * document, unless the list is moving, which must not stop.
     */
    internal fun follow(distance: Float) {
        if (list.firstVisibleItemIndex != start(size = 1)) return
        if (list.isScrollInProgress) {
            list.dispatchRawDelta(distance)
        } else {
            val offset = list.firstVisibleItemScrollOffset + distance.roundToInt()
            list.requestScrollToItem(list.firstVisibleItemIndex, offset.coerceAtLeast(0))
        }
    }

    private fun start(size: Int) = entriesBefore ?: (list.layoutInfo.totalItemsCount - entriesAfter - size)
}

/** Adds [readme] to a list. Nothing else in the list may have the key `readme page`. */
fun LazyListScope.readme(readme: Readme) = readme.addTo(this)

/**
 * Prepares [html] from GitHub for [readme]. Returns null until that is done. Links inside the document scroll to their target at
 * [place]. [repo], [ref] and [path] (the folder of the document) resolve relative links and images. Like on github.com the text is
 * smaller [onProfile].
 */
@Composable
fun rememberReadme(
    html: String,
    place: ReadmePlace,
    repo: RepoId? = null,
    ref: String? = null,
    path: String = "",
    onProfile: Boolean = false,
): Readme? {
    val document = rememberHtmlDocument(html, repo, ref, path)
    val colors = PrimerTheme.colors
    val github = koinInject<GitHubClient>()
    val navigator = LocalNavigator.current
    val copy = rememberCopy()
    val imageSizes = koinInject<ImageSizes>()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentPlace by rememberUpdatedState(place)
    // Kept when the user comes back from another screen, so that the list is still at the same place.
    val height = rememberSaveable(html) { mutableFloatStateOf(UNKNOWN_HEIGHT) }
    val currentHeight by rememberUpdatedState(height)
    val currentDocument by rememberUpdatedState(document)
    var shownImage by remember { mutableStateOf<InlineImage?>(null) }
    val events = remember(navigator, github, copy, imageSizes, density) {
        ReadmeEvents(
            navigator, github, copy, imageSizes,
            document = { currentDocument },
            onHeight = { new, shift ->
                currentHeight.floatValue = new
                if (shift != 0f) currentPlace.follow(with(density) { shift.dp.toPx() })
            },
            onPlace = { top -> scope.launch { currentPlace.scrollTo(0, with(density) { top.dp.roundToPx() }, size = 1) } },
            showImage = { shownImage = it },
        )
    }
    val page = rememberPageView(colors.isDark, events)
    val content = remember(html, repo, ref, path, colors, onProfile) { PageContent(html, repo, ref, path, colors, onProfile) }
    if (page != null && document != null) {
        LaunchedEffect(page, content) {
            // A page that was kept while another screen was open is still complete.
            if (page.requested == content) return@LaunchedEffect
            imageSizes.measure(document.imagesWithoutSize(colors.isDark), MEASURING_TIME)
            val built = withContext(Dispatchers.Default) {
                buildPage(html, document.links, colors, PageParts.load(), isSmall = onProfile, sizeOf = imageSizes::known)
            }
            page.show(content, built, github.host.webUrl)
        }
        shownImage?.let { ImageViewer(it, document, onDismiss = { shownImage = null }) }
    }
    return remember(document, page, content, height) {
        document?.let {
            Readme(
                it, page, content, height,
                scrollTo = { position -> scope.launch { currentPlace.scrollTo(position, 0, it.size) } },
                showStart = { currentPlace.show(size = 1) },
                scope,
            )
        }
    }
}

private class ReadmeEvents(
    private val navigator: Navigator,
    private val github: GitHubClient,
    private val copy: Copy,
    private val imageSizes: ImageSizes,
    private val document: () -> HtmlDocument?,
    private val onHeight: (height: Float, shift: Float) -> Unit,
    private val onPlace: (Float) -> Unit,
    private val showImage: (InlineImage) -> Unit,
) : PageEvents {
    override fun onHeight(height: Float, shift: Float) = onHeight.invoke(height, shift)

    override fun onImageSize(url: String, size: Size) = imageSizes.remember(url, size)

    override fun onPlace(top: Float) = onPlace.invoke(top)

    override fun onOpen(url: String) = navigator.openUrl(url)

    override fun onImage(url: String, description: String) = showImage(InlineImage(lightUrl = url, darkUrl = url, alt = description))

    override fun onCopy(text: String) = copy(text)

    override suspend fun loadFile(url: String): ByteArray? =
        document()?.links?.repoFile(url)?.let { file -> runCatching { github.loadRepoFile(file) }.getOrNull() }
}

/** Enough for whatever comes after the document to stay out of sight until its height is known. */
private const val UNKNOWN_HEIGHT = 1_000f

/** Text that is there a little later is better than text that jumps away while somebody reads it. Usually this takes far less. */
private val MEASURING_TIME = 800.milliseconds
