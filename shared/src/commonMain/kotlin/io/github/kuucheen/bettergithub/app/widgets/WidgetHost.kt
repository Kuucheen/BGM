package io.github.kuucheen.bettergithub.app.widgets

import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey

/** The part of the system that shows widgets. Each platform provides it through Koin. */
interface WidgetHost {
    /** What the widgets on the home screen need. */
    suspend fun installed(): Set<WidgetKey>

    /** Draws all widgets again with what is stored. */
    suspend fun redraw()
}
