package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.HtmlDocument
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator

/** Shows an image on the whole screen, where it can be enlarged with two fingers or a double tap. */
@Composable
internal fun ImageViewer(image: InlineImage, document: HtmlDocument, onDismiss: () -> Unit) {
    val colors = PrimerTheme.colors
    val navigator = LocalNavigator.current
    val url = image.urlFor(colors.isDark) ?: return
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(colors.background.default).safeDrawingPadding()) {
            ZoomableImage(url, image.alt, document)
            Row(
                Modifier.fillMaxWidth().background(colors.background.default).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(Octicons.X24, "Close", onDismiss)
                Text(
                    image.alt,
                    Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = PrimerTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(Octicons.LinkExternal24, "Open in browser", { navigator.openInBrowser(url) })
                IconButton(Octicons.ShareAndroid24, "Share", { navigator.share(url) })
            }
        }
    }
}

@Composable
private fun ZoomableImage(url: String, alt: String, document: HtmlDocument) {
    val source = rememberImageSource(url, document, isFullSize = true)
    val zoom = remember { ZoomState() }
    var isLoading by remember { mutableStateOf(true) }
    if (source.hasFailed) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Blankslate("This image couldn't be loaded", icon = Octicons.Image24) }
        return
    }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom.toggle(it, size.toSize()) }) }
            .pointerInput(Unit) {
                detectTransformGestures { center, pan, factor, _ -> zoom.transform(center, pan, factor, size.toSize()) }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = source.request,
            contentDescription = alt.ifBlank { "Image" },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            },
            contentScale = ContentScale.Fit,
            onSuccess = { isLoading = false },
            onError = { source.onError() },
        )
        if (isLoading) Spinner(Modifier.size(32.dp))
    }
}

/** [offset] moves the center of the image, which is where it is scaled from. */
@Stable
internal class ZoomState {
    var scale by mutableStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    fun toggle(position: Offset, area: Size) =
        transform(position, Offset.Zero, if (scale > 1f) 1f / scale else DOUBLE_TAP_SCALE, area)

    /** Keeps what is below the fingers in place, and the image on the screen. */
    fun transform(center: Offset, pan: Offset, factor: Float, area: Size) {
        val newScale = (scale * factor).coerceIn(1f, MAX_SCALE)
        val fromMiddle = center - Offset(area.width / 2, area.height / 2)
        val moved = fromMiddle - (fromMiddle - offset) * (newScale / scale) + pan
        val limitX = area.width * (newScale - 1) / 2
        val limitY = area.height * (newScale - 1) / 2
        offset = Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY))
        scale = newScale
    }

    private companion object {
        const val DOUBLE_TAP_SCALE = 2.5f
        const val MAX_SCALE = 10f
    }
}
