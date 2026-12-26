package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.code.CodeBlock
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.ui.imageSizeOf
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.parentPath

private val ROW_NUMBER_WIDTH = 48.dp
private const val WIDEST_COLUMN = 36
private const val WIDTH_SAMPLE = 200

/** Compose can't lay out anything that is much wider. */
private const val MAX_COLUMNS = 100

/** More never fits into the four lines of a cell. */
private const val LONGEST_VALUE = 500

/** An image that can be zoomed with two fingers or a double tap. */
@Composable
fun ZoomableImage(bytes: ByteArray, description: String, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .background(PrimerTheme.colors.background.inset)
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    scale = if (scale > 1f) 1f else 3f
                    offset = Offset.Zero
                })
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 12f)
                    val limit = Offset(size.width * (scale - 1) / 2, size.height * (scale - 1) / 2)
                    offset = Offset((offset.x + pan.x).coerceIn(-limit.x, limit.x), (offset.y + pan.y).coerceIn(-limit.y, limit.y))
                }
            },
        Alignment.Center,
    ) {
        AsyncImage(
            bytes,
            description,
            Modifier.fillMaxSize().padding(16.dp).graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
            contentScale = ContentScale.Inside,
        )
    }
}

/** Values separated by commas or tabs, with the first row as the heading. */
@Composable
fun TableView(rows: List<List<String>>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return Blankslate("This file is empty", modifier, icon = Octicons.Table24)
    val widths = remember(rows) { columnWidths(rows) }
    val columns = remember(rows) { rows.maxOf { it.size } }
    Column(modifier.fillMaxSize()) {
        if (columns > MAX_COLUMNS) Banner("Only the first $MAX_COLUMNS of $columns columns are shown.", Modifier.padding(16.dp))
        Table(rows, widths)
    }
}

@Composable
private fun Table(rows: List<List<String>>, widths: List<Dp>) {
    Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
        LazyColumn(Modifier.width(ROW_NUMBER_WIDTH + widths.fold(0.dp) { sum, width -> sum + width })) {
            stickyHeader { TableLine(null, rows.first(), widths) }
            items(rows.size - 1) { TableLine(it + 2, rows[it + 1], widths) }
        }
    }
}

private fun columnWidths(rows: List<List<String>>): List<Dp> {
    val sample = rows.take(WIDTH_SAMPLE)
    return List(sample.maxOf { it.size }.coerceAtMost(MAX_COLUMNS)) { column ->
        val longest = sample.maxOf { it.getOrNull(column)?.length ?: 0 }
        24.dp + 8.dp * longest.coerceIn(3, WIDEST_COLUMN)
    }
}

/** One line of a table. The heading has no [number]. */
@Composable
private fun TableLine(number: Int?, values: List<String>, widths: List<Dp>) {
    val colors = PrimerTheme.colors
    Column(Modifier.background(if (number == null) colors.background.muted else colors.background.default)) {
        Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                number?.toString().orEmpty(),
                Modifier.width(ROW_NUMBER_WIDTH).padding(end = 8.dp),
                style = PrimerTheme.typography.caption,
                color = colors.foreground.muted,
                textAlign = TextAlign.End,
            )
            widths.forEachIndexed { column, width ->
                Text(
                    values.getOrNull(column).orEmpty().take(LONGEST_VALUE),
                    Modifier.width(width).padding(horizontal = 12.dp, vertical = 8.dp),
                    style = PrimerTheme.typography.bodySmall,
                    fontWeight = if (number == null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Divider()
    }
}

@Composable
fun NotebookView(notebook: Notebook, location: Location, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(notebook.cells) { cell ->
            when (cell) {
                is NotebookCell.Markdown ->
                    if (cell.html == null) Text(cell.source) else GitHubHtml(
                        cell.html,
                        repo = location.repo,
                        ref = location.ref,
                        path = location.path.parentPath(),
                    )
                is NotebookCell.Code -> CodeCell(cell, notebook.language)
            }
        }
    }
}

/** Keeps the place of the image free until it is drawn. */
private fun NotebookOutput.Image.proportions(): Modifier =
    imageSizeOf(bytes)?.let { Modifier.aspectRatio(it.width / it.height) } ?: Modifier

@Composable
private fun CodeCell(cell: NotebookCell.Code, language: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("In [${cell.count ?: " "}]", style = PrimerTheme.typography.codeInline, color = PrimerTheme.colors.foreground.accent)
        CodeBlock(cell.source, language, Modifier.fillMaxWidth().background(PrimerTheme.colors.background.muted, PrimerShape))
        cell.outputs.forEach { output ->
            when (output) {
                is NotebookOutput.Text -> CodeBlock(output.text, null, Modifier.fillMaxWidth())
                is NotebookOutput.Image -> AsyncImage(
                    output.bytes,
                    "Output",
                    Modifier.fillMaxWidth().then(remember(output) { output.proportions() }),
                    contentScale = ContentScale.FillWidth,
                )
            }
        }
    }
}
