package io.github.kuucheen.bettergithub.widgets

import android.app.Application
import android.appwidget.AppWidgetHostView
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.os.Looper
import android.view.View
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.kuucheen.bettergithub.app.widgets.toWidgetPalette
import io.github.kuucheen.bettergithub.core.designsystem.PrimerThemeName
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetLayout
import io.github.kuucheen.bettergithub.feature.widgets.WidgetSetup
import io.github.kuucheen.bettergithub.widgets.ui.WidgetView
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Draws all widgets into `build/widgets`. The pictures of the normal size are also what launchers show before somebody adds a widget:
 * after changing how widgets look, copy `widget_preview_*.png` from there to `androidApp/src/main/res/drawable-nodpi`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "xhdpi")
class WidgetPreviewsTest {
    @get:Rule
    val workManager = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    private val context: Application = ApplicationProvider.getApplicationContext()
    private val palette = PrimerThemeName.Light.colors().toWidgetPalette()
    private val setup = WidgetSetup("1", "https://github.com", palette, PrimerThemeName.Dark.colors().toWidgetPalette())
    private val folder = File("build/widgets").apply { mkdirs() }

    @AfterTest
    fun stop() = stopKoin()

    @Test
    fun everyKind() = WidgetKind.entries.forEach { kind ->
        draw("widget_preview_${kind.name.replace(Regex("(?<=.)(?=[A-Z])"), "_").lowercase()}", kind, kind.usualSize)
    }

    @Test
    fun small() = WidgetKind.entries.forEach { draw("small_${it.name}", it, DpSize(150.dp, 160.dp)) }

    @Test
    fun large() = listOf(WidgetKind.Inbox, WidgetKind.Work, WidgetKind.Contributions, WidgetKind.Streak, WidgetKind.Repository)
        .forEach { draw("large_${it.name}", it, DpSize(380.dp, 320.dp)) }

    @Test
    @Config(qualifiers = "+night")
    fun night() = listOf(WidgetKind.Pulls, WidgetKind.Contributions, WidgetKind.Repository)
        .forEach { draw("night_${it.name}", it, it.usualSize) }

    @Test
    fun withoutContent() {
        val size = WidgetKind.Pulls.usualSize
        draw("empty", WidgetKind.Pulls, size, content = WidgetContent(0, count = "0"))
        draw("problem", WidgetKind.Pulls, size, content = WidgetContent(0, problem = "Your token is missing a permission for this."))
        draw("loading", WidgetKind.Pulls, size, content = null)
        draw("signed_out", WidgetKind.Pulls, size, setup.copy(accountId = null))
        draw("no_repository", WidgetKind.Runs, size, key = null)
    }

    private val WidgetKind.usualSize
        get() = when (layout) {
            WidgetLayout.Streak -> DpSize(170.dp, 170.dp)
            WidgetLayout.Repository -> DpSize(340.dp, 260.dp)
            WidgetLayout.Contributions -> DpSize(340.dp, 160.dp)
            else -> DpSize(340.dp, 200.dp)
        }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun draw(
        name: String,
        kind: WidgetKind,
        size: DpSize,
        setup: WidgetSetup = this.setup,
        key: WidgetKey? = WidgetKey(kind, "octocat/hello-world".takeIf { kind.needsRepository }),
        content: WidgetContent? = sampleContent(kind),
    ) {
        val views = runBlocking { GlanceRemoteViews().compose(context, size) { WidgetView(1, kind, key, setup, content) } }.remoteViews
        val density = context.resources.displayMetrics.density
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        // Lists stay empty in any other view.
        val parent = AppWidgetHostView(context)
        parent.addView(views.apply(context, parent))
        // Lists only get their rows after the first time.
        repeat(2) {
            parent.forceLayout()
            parent.measure(exactly(width), exactly(height))
            parent.layout(0, 0, width, height)
            shadowOf(Looper.getMainLooper()).idle()
        }
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        // Usually done by launchers.
        val radius = 20 * density
        canvas.clipPath(Path().apply { addRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, Path.Direction.CW) })
        parent.draw(canvas)
        folder.resolve("$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val colors = (0 until height step 5).flatMap { y -> (0 until width step 5).map { x -> picture.getPixel(x, y) } }.toSet()
        assertTrue(colors.size > 3, "$name is blank")
    }

    private fun exactly(size: Int) = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY)
}
