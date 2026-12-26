package io.github.kuucheen.bettergithub.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** What Android tells about the widgets of one kind. The names of the subclasses say which kind, see [AndroidWidgetHost]. */
internal abstract class WidgetReceiver : GlanceAppWidgetReceiver(), KoinComponent {
    private val host: AndroidWidgetHost by inject()

    override val glanceAppWidget: GlanceAppWidget = BgmWidget()

    /** Also called after every start of the device and every update of the app. */
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        // First, because Android calls this again whenever WorkManager runs out of work, which would never end.
        WidgetWorker.schedule(context)
        WidgetWorker.refreshNow(context)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach(host::forget)
        if (host.isEmpty) WidgetWorker.cancel(context)
    }
}

internal class InboxWidget : WidgetReceiver()
internal class PullsWidget : WidgetReceiver()
internal class ReviewsWidget : WidgetReceiver()
internal class IssuesWidget : WidgetReceiver()
internal class WorkWidget : WidgetReceiver()
internal class ContributionsWidget : WidgetReceiver()
internal class StreakWidget : WidgetReceiver()
internal class FavoritesWidget : WidgetReceiver()
internal class ReleasesWidget : WidgetReceiver()
internal class TrendingWidget : WidgetReceiver()
internal class ShortcutsWidget : WidgetReceiver()
internal class RepositoryWidget : WidgetReceiver()
internal class RunsWidget : WidgetReceiver()
internal class OpenIssuesWidget : WidgetReceiver()
internal class OpenPullsWidget : WidgetReceiver()
