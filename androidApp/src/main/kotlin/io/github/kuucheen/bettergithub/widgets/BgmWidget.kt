package io.github.kuucheen.bettergithub.widgets

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.provideContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetStore
import io.github.kuucheen.bettergithub.widgets.ui.WidgetView
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Draws every kind of widget. It is one class for all of them, so it asks Android for the kind each time. */
internal class BgmWidget : GlanceAppWidget(), KoinComponent {
    private val store: WidgetStore by inject()
    private val host: AndroidWidgetHost by inject()

    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val kind = host.kindOf(widgetId) ?: return
        provideContent {
            // A widget that was drawn a moment ago is still composed, and only notices what it observes.
            val revision by store.revision.collectAsState()
            val setup = remember(revision) { store.setup() }
            val key = remember(revision) { host.keyOf(widgetId) }
            val content = remember(revision) { key?.let(store::content) }
            WidgetView(widgetId, kind, key, setup, content)
        }
    }
}

/** The button at the top of widgets. */
internal class RefreshWidgets : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) = WidgetWorker.refreshNow(context)
}
