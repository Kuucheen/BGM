package io.github.kuucheen.bettergithub.app.widgets

import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** What only Swift can do, because WidgetKit doesn't exist for other languages. Implemented in the Xcode project. */
interface SystemWidgets {
    /** The folder the app shares with its widgets, or null if the app was signed without the right to share one. */
    val folder: String?

    /** Passes on the widgets on the home screen in the form of [WidgetKey.toString]. */
    fun findInstalled(onResult: (List<String>) -> Unit)

    fun reload()
}

internal class IosWidgetHost(private val system: SystemWidgets) : WidgetHost {
    /** Without a shared folder no widget could read what is loaded for it. */
    val canShare: Boolean get() = system.folder != null

    override suspend fun installed(): Set<WidgetKey> {
        if (!canShare) return emptySet()
        return suspendCancellableCoroutine { continuation ->
            system.findInstalled { names -> continuation.resume(names.mapNotNullTo(HashSet(), WidgetKey::parse)) }
        }
    }

    override suspend fun redraw() = system.reload()
}
