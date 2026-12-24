package io.github.kuucheen.bettergithub.core.markup.render

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.markup.html.ColorSwatch
import io.github.kuucheen.bettergithub.core.markup.html.InlineImage
import io.github.kuucheen.bettergithub.core.markup.html.InlineStyle
import io.github.kuucheen.bettergithub.core.markup.html.RichText
import io.github.kuucheen.bettergithub.core.markup.html.Span

/** Text with links, images and boxes behind code. [changedWord] marks what differs in a suggested change. */
@Composable
internal fun RichTextView(
    text: RichText,
    style: TextStyle,
    modifier: Modifier = Modifier,
    softWrap: Boolean = true,
    changedWord: Color = Color.Unspecified,
) {
    val colors = PrimerTheme.colors
    val palette = TextPalette(colors, PrimerTheme.typography.mono, changedWord)
    val openLink = LocalMarkup.current.actions.openLink
    val annotated = remember(text, palette, openLink) { text.toAnnotatedString(palette, openLink) }
    val boxes = remember(text) { text.spans.filter { it.style == InlineStyle.Code || it.style == InlineStyle.Keyboard } }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var width by remember { mutableIntStateOf(0) }
    val hasImages = text.images.isNotEmpty()
    BasicText(
        text = annotated,
        modifier = modifier
            .then(if (hasImages) Modifier.onAvailableWidth { width = it } else Modifier)
            .then(if (boxes.isEmpty()) Modifier else Modifier.drawBehind { layout?.let { drawBoxes(it, boxes, colors) } }),
        style = if (hasImages) style.growingWithImages() else style,
        onTextLayout = if (boxes.isEmpty()) null else { result -> layout = result },
        softWrap = softWrap,
        inlineContent = if (text.objects.isEmpty()) emptyMap() else inlineContent(text, style, width),
    )
}

/** Lets lines become taller than usual when there is an image in them. */
private fun TextStyle.growingWithImages() =
    copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None, LineHeightStyle.Mode.Minimum))

private fun Modifier.onAvailableWidth(action: (Int) -> Unit) = layout { measurable, constraints ->
    if (constraints.hasBoundedWidth) action(constraints.maxWidth)
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

@Composable
private fun inlineContent(text: RichText, style: TextStyle, availableWidth: Int): Map<String, InlineTextContent> {
    val density = LocalDensity.current
    val document = LocalMarkup.current.document
    val isDark = PrimerTheme.colors.isDark
    val maxWidth = with(density) { if (availableWidth > 0) availableWidth.toDp().value else DEFAULT_IMAGE_WIDTH }
    val emojiSize = with(density) { style.fontSize.toDp().value * EMOJI_SCALE }
    fun placeholder(width: Float, height: Float, align: PlaceholderVerticalAlign): Placeholder {
        fun sp(value: Float): TextUnit = with(density) { value.dp.toSp() }
        return Placeholder(sp(width), sp(height), align)
    }
    return text.objects.withIndex().associate { (index, item) ->
        "$index" to when (item) {
            is ColorSwatch -> {
                val space = placeholder(SWATCH_SIZE + 2 * SWATCH_GAP, SWATCH_SIZE, PlaceholderVerticalAlign.TextCenter)
                InlineTextContent(space) { Swatch(item) }
            }
            is InlineImage -> {
                val size = when {
                    item.urlFor(isDark) == null -> Size(0.1f, 0.1f)
                    item.isEmoji -> Size(emojiSize, emojiSize)
                    else -> item.displaySize(document.imageSizes[item.urlFor(isDark)], maxWidth) ?: Size(emojiSize, emojiSize)
                }
                val align = if (item.isEmoji) PlaceholderVerticalAlign.TextCenter else PlaceholderVerticalAlign.Center
                InlineTextContent(placeholder(size.width, size.height, align)) {
                    DocumentImage(item, Modifier.fillMaxSize(), inText = true)
                }
            }
        }
    }
}

@Composable
private fun Swatch(swatch: ColorSwatch) {
    Box(
        Modifier.fillMaxSize().padding(horizontal = SWATCH_GAP.dp)
            .background(Color(swatch.argb), CircleShape)
            .border(1.dp, PrimerTheme.colors.border.muted, CircleShape),
    )
}

private fun DrawScope.drawBoxes(layout: TextLayoutResult, boxes: List<Span>, colors: PrimerColors) {
    val length = layout.layoutInput.text.length
    val fontSize = layout.layoutInput.style.fontSize.toPx()
    boxes.filter { it.end <= length }.forEach { box ->
        val isKey = box.style == InlineStyle.Keyboard
        val size = fontSize * if (isKey) KEY_SCALE else CODE_SCALE
        val firstLine = layout.getLineForOffset(box.start)
        val lastLine = layout.getLineForOffset(box.end - 1)
        for (line in firstLine..lastLine) {
            val start = if (line == firstLine) layout.getHorizontalPosition(box.start, true) else layout.getLineLeft(line)
            val end = if (line == lastLine) layout.getBoundingBox(box.end - 1).right else layout.getLineRight(line)
            val baseline = layout.getLineBaseline(line)
            val left = minOf(start, end) - if (line == firstLine) size * BOX_PADDING else 0f
            val topLeft = Offset(left, baseline - size * BOX_ASCENT)
            val area = Size(maxOf(start, end) - left, size * (BOX_ASCENT + BOX_DESCENT))
            if (isKey) {
                drawKey(topLeft, area, colors)
            } else {
                drawRoundRect(colors.background.neutralMuted, topLeft, area, CornerRadius(6.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawKey(topLeft: Offset, size: Size, colors: PrimerColors) {
    val radius = CornerRadius(6.dp.toPx())
    val line = 1.dp.toPx()
    // The lower edge of a key looks thicker.
    drawRoundRect(colors.border.default, topLeft, size.copy(height = size.height + line), radius)
    drawRoundRect(colors.background.muted, topLeft, size, radius)
    drawRoundRect(colors.border.default, topLeft, size, radius, Stroke(line))
}

private const val DEFAULT_IMAGE_WIDTH = 240f
private const val EMOJI_SCALE = 1.25f
private const val SWATCH_SIZE = 9f
private const val SWATCH_GAP = 4f
private const val BOX_ASCENT = 1.15f
private const val BOX_DESCENT = 0.45f
