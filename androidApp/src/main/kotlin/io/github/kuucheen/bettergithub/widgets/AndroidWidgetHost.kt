package io.github.kuucheen.bettergithub.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.core.content.edit
import androidx.glance.appwidget.updateAll
import io.github.kuucheen.bettergithub.app.widgets.WidgetHost
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetStore

/** Knows the widgets on the home screen and remembers which repositories the user chose for them. */
internal class AndroidWidgetHost(private val context: Context, private val store: WidgetStore) : WidgetHost {
    private val manager = AppWidgetManager.getInstance(context)

    /** Not with the other settings, because the numbers of widgets mean nothing after a backup is restored on another device. */
    private val repositories = context.getSharedPreferences("widgets", Context.MODE_PRIVATE)

    private val ids: List<Int>
        get() = WidgetKind.entries.flatMap { manager.getAppWidgetIds(ComponentName(context, it.receiverName)).asIterable() }

    val isEmpty: Boolean get() = ids.isEmpty()

    fun kindOf(id: Int): WidgetKind? {
        val receiver = manager.getAppWidgetInfo(id)?.provider?.className
        return WidgetKind.entries.firstOrNull { it.receiverName == receiver }
    }

    /** Null as long as the user hasn't chosen a repository for a widget that needs one. */
    fun keyOf(id: Int): WidgetKey? {
        val kind = kindOf(id) ?: return null
        val repository = if (kind.needsRepository) repositories.getString("$id", null) ?: return null else null
        return WidgetKey(kind, repository)
    }

    fun choose(id: Int, repository: String) {
        repositories.edit { putString("$id", repository) }
        store.touch()
    }

    fun forget(id: Int) = repositories.edit { remove("$id") }

    override suspend fun installed(): Set<WidgetKey> = ids.mapNotNullTo(HashSet(), ::keyOf)

    override suspend fun redraw() = BgmWidget().updateAll(context)
}

/** Android stores this name for every widget on the home screen, so the receivers must not be renamed. */
internal val WidgetKind.receiverName: String get() = "io.github.kuucheen.bettergithub.widgets.${name}Widget"
