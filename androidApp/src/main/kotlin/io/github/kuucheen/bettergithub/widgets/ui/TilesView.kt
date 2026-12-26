package io.github.kuucheen.bettergithub.widgets.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTile

/** As many of [tiles] as fit, all of the same size. */
@Composable
internal fun TilesView(tiles: List<WidgetTile>) {
    val size = LocalSize.current
    val columns = if (size.width >= 230.dp) 3 else 2
    val rows = ((size.height - HEADER_HEIGHT) / 56.dp).toInt().coerceIn(1, (tiles.size + columns - 1) / columns)
    Column(GlanceModifier.fillMaxSize().padding(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
        tiles.take(columns * rows).chunked(columns).forEach { TileRow(it, GlanceModifier.defaultWeight()) }
    }
}

@Composable
internal fun TileRow(tiles: List<WidgetTile>, modifier: GlanceModifier) = Row(modifier.fillMaxWidth()) {
    tiles.forEach { tile -> Box(GlanceModifier.defaultWeight().padding(3.dp)) { TileView(tile) } }
}

@Composable
private fun TileView(tile: WidgetTile) {
    val theme = LocalWidgetTheme.current
    val isSmall = LocalSize.current.width < 200.dp
    Column(
        GlanceModifier.fillMaxSize().tileShape().padding(horizontal = 2.dp).clickable(open(tile.url)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(tile.icon, tile.tone, size = if (isSmall) 14 else 16)
            val value = tile.value
            if (value != null) {
                Spacer(GlanceModifier.width(if (isSmall) 3.dp else 6.dp))
                Text(value, style = if (isSmall) theme.smallNumber else theme.number, maxLines = 1)
            }
        }
        if (tile.value == null) Spacer(GlanceModifier.height(2.dp))
        Text(tile.title, style = if (isSmall) theme.smallDetail else theme.detail, maxLines = 1)
    }
}

/** The numbers of a repository, and what happened last in it if there is room for that. */
@Composable
internal fun RepositoryView(content: WidgetContent) {
    val size = LocalSize.current
    val columns = if (size.width >= 270.dp) 4 else 2
    val room = size.height - HEADER_HEIGHT - 64.dp * (content.tiles.size / columns)
    val showsDescription = content.description != null && room >= 40.dp
    val rows = content.rows.take(((room - if (showsDescription) 40.dp else 0.dp) / 48.dp).toInt().coerceAtLeast(0))
    Column(GlanceModifier.fillMaxSize().padding(bottom = 8.dp)) {
        if (showsDescription) {
            val modifier = GlanceModifier.padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
            Text(content.description.orEmpty(), modifier, LocalWidgetTheme.current.detail, maxLines = 2)
        }
        Column((if (rows.isEmpty()) GlanceModifier.defaultWeight() else GlanceModifier).fillMaxWidth().padding(horizontal = 8.dp)) {
            // Tiles fill small widgets, but would look empty if they did that in large ones.
            content.tiles.chunked(columns).forEach {
                TileRow(it, if (rows.isEmpty()) GlanceModifier.defaultWeight() else GlanceModifier.height(64.dp))
            }
        }
        rows.forEach { RowView(it) }
    }
}
