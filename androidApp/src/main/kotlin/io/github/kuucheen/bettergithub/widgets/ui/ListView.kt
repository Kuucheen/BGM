package io.github.kuucheen.bettergithub.widgets.ui

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.Text
import io.github.kuucheen.bettergithub.core.common.shortRelativeTime
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import kotlin.time.Instant

@Composable
internal fun ListView(kind: WidgetKind, url: String, content: WidgetContent) {
    if (content.rows.isEmpty()) {
        val icon = if (content.count != null) WidgetIcon.CheckCircle else kind.icon
        return Message(icon, kind.emptyText, open(url))
    }
    LazyColumn(GlanceModifier.fillMaxSize()) {
        items(content.rows) { RowView(it) }
        item { UpdatedAt(content.loadedAt) }
    }
}

@Composable
internal fun RowView(row: WidgetRow) {
    val theme = LocalWidgetTheme.current
    val isWide = LocalSize.current.width >= 200.dp
    val time = row.time
    Row(
        GlanceModifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).clickable(open(row.url)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(row.icon, row.tone)
        Spacer(GlanceModifier.width(10.dp))
        Column(GlanceModifier.defaultWeight()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(row.title, GlanceModifier.defaultWeight(), theme.body, maxLines = 1)
                if (isWide && time != null) {
                    Text(Instant.fromEpochSeconds(time).shortRelativeTime(), GlanceModifier.padding(start = 8.dp), theme.detail)
                }
            }
            Details(row)
        }
    }
}

@Composable
private fun Details(row: WidgetRow) {
    val theme = LocalWidgetTheme.current
    val status = row.status
    if (status == null && row.detail.isEmpty()) return
    Row(GlanceModifier.fillMaxWidth()) {
        if (status != null) Text(status, style = theme.style(row.statusTone, 12), maxLines = 1)
        val detail = if (status != null && row.detail.isNotEmpty()) " · ${row.detail}" else row.detail
        Text(detail, GlanceModifier.defaultWeight(), theme.detail, maxLines = 1)
    }
}

/** Tells apart an inbox without news from a phone without a connection. */
@Composable
private fun UpdatedAt(seconds: Long) {
    val context = LocalContext.current
    val format = DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_ABBREV_ALL
    val time = DateUtils.formatDateTime(context, seconds * 1000, format)
    Box(GlanceModifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text("Updated $time", style = LocalWidgetTheme.current.detail)
    }
}
