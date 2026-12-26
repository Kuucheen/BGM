package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Precision
import coil3.size.Size as ImageSize
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.HtmlDocument
import io.github.kuucheen.bettergithub.core.markup.html.Align
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import io.github.kuucheen.bettergithub.core.markup.html.TextPart
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.ImageSizes
import org.koin.compose.koinInject

/** Images next to each other, such as the badges at the top of a README. */
@Composable
internal fun ImageRow(part: TextPart.Images, align: Align, modifier: Modifier = Modifier) {
    val isDark = PrimerTheme.colors.isDark
    val sizes = LocalMarkup.current.document.imageSizes
    val horizontal = when (part.align ?: align) {
        Align.Start -> Alignment.Start
        Align.Center -> Alignment.CenterHorizontally
        Align.End -> Alignment.End
    }
    FlowRow(modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp, horizontal), Arrangement.spacedBy(4.dp)) {
        part.images.forEach { image ->
            val url = image.urlFor(isDark)
            if (url != null) DocumentImage(image, Modifier.imageSize(image, sizes[url]))
        }
    }
}

private fun Modifier.imageSize(image: InlineImage, natural: Size?) = layout { measurable, constraints ->
    val maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth.toDp().value else Float.MAX_VALUE
    val size = image.displaySize(natural, maxWidth)
    if (size == null) {
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val width = size.width.dp.roundToPx().coerceAtLeast(1)
    val height = size.height.dp.roundToPx().coerceAtLeast(1)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    // Not the size of the placeable: when a table asks how wide its columns should be, that is the size of the file.
    layout(width, height) { placeable.place(0, 0) }
}

/**
 * One image. Tapping it follows its link or shows it in full, except for small ones without a link such as badges.
 * Images [inText] have no room for their description if they can't be loaded.
 */
@Composable
internal fun DocumentImage(image: InlineImage, modifier: Modifier = Modifier, inText: Boolean = false) {
    val markup = LocalMarkup.current
    val url = image.urlFor(PrimerTheme.colors.isDark) ?: return
    val imageSizes = koinInject<ImageSizes>()
    val source = rememberImageSource(url, markup.document)
    val link = image.link
    val natural = markup.document.imageSizes[url]
    val isWorthShowing = !image.isEmoji && !source.hasFailed && natural != null && natural.height > MAX_BADGE_HEIGHT
    val tap = when {
        link != null -> Modifier.clickable(role = Role.Button) { markup.actions.openLink(link) }
        isWorthShowing -> Modifier.clickable(role = Role.Image) { markup.actions.showImage(image) }
        else -> Modifier
    }
    when {
        source.hasFailed -> MissingImage(image, showsText = !inText && image.alt.isNotBlank(), modifier.then(tap))
        else -> AsyncImage(
            model = source.request,
            contentDescription = image.alt.ifBlank { null },
            modifier = modifier.then(tap),
            contentScale = ContentScale.FillBounds,
            onSuccess = { state ->
                val loaded = state.result.image
                val size = Size(loaded.width.toFloat(), loaded.height.toFloat())
                // Large images are made smaller while they are read, so what is known already is more exact.
                if (!state.result.isSampled || natural == null) {
                    markup.document.imageSizes[url] = size
                    imageSizes.remember(url, size)
                }
            },
            onError = { source.onError() },
        )
    }
}

/** Keeps track of where an image can come from. */
internal class ImageSourceState(private val requests: List<ImageRequest>) {
    private var attempt by mutableStateOf(0)
    val request: ImageRequest? get() = requests.getOrNull(attempt)
    val hasFailed: Boolean get() = attempt >= requests.size

    fun onError() {
        attempt++
    }
}

@Composable
internal fun rememberImageSource(url: String, document: HtmlDocument, isFullSize: Boolean = false): ImageSourceState {
    val context = LocalPlatformContext.current
    val github = koinInject<GitHubClient>()
    val screenWidth = LocalWindowInfo.current.containerSize.width
    return remember(url, document, isFullSize, screenWidth) {
        val size = if (isFullSize) ImageSize.ORIGINAL else ImageSize(Dimension(screenWidth.coerceAtLeast(1)), Dimension.Undefined)
        fun request(data: Any) = ImageRequest.Builder(context).data(data)
            .fetcherFactory(RepoFileFetcher.Factory(github))
            .decoderFactory(NaturalSizeSvgDecoder.Factory)
            .memoryCacheKey(if (isFullSize) "$url full" else url)
            .size(size)
            .precision(Precision.INEXACT)
            .build()
        ImageSourceState(listOfNotNull(request(url), document.links.repoFile(url)?.let(::request)))
    }
}

@Composable
private fun MissingImage(image: InlineImage, showsText: Boolean, modifier: Modifier) {
    val colors = PrimerTheme.colors
    if (!showsText) {
        Box(modifier, contentAlignment = Alignment.Center) { Octicon(Octicons.Image16, image.alt, tint = colors.foreground.muted) }
        return
    }
    Row(
        modifier.background(colors.background.muted).padding(horizontal = 6.dp, vertical = 2.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Octicon(Octicons.Image16, null, tint = colors.foreground.muted)
        Text(
            image.alt,
            color = if (image.link != null) colors.foreground.link else colors.foreground.muted,
            style = PrimerTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MAX_BADGE_HEIGHT = 48f
