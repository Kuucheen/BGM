package io.github.kuucheen.bettergithub.widgets.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import io.github.kuucheen.bettergithub.MainActivity
import io.github.kuucheen.bettergithub.R
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKey
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetLayout
import io.github.kuucheen.bettergithub.feature.widgets.WidgetSetup
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import io.github.kuucheen.bettergithub.feature.widgets.url
import io.github.kuucheen.bettergithub.widgets.ChooseRepositoryActivity
import io.github.kuucheen.bettergithub.widgets.RefreshWidgets

/** A whole widget. [key] is null as long as it needs a repository, [content] until something was loaded. */
@Composable
internal fun WidgetView(widgetId: Int, kind: WidgetKind, key: WidgetKey?, setup: WidgetSetup?, content: WidgetContent?) {
    // Missing only until the app has started for the first time.
    if (setup == null) return
    val context = LocalContext.current
    CompositionLocalProvider(LocalWidgetTheme provides WidgetTheme(setup)) {
        Box(GlanceModifier.fillMaxSize().appWidgetBackground().widgetShape()) {
            when {
                setup.accountId == null -> Message(kind.icon, "Sign in to BGM to use this widget.", actionStartActivity(context.app()))
                key == null -> {
                    val choose = ChooseRepositoryActivity.intent(context, widgetId).tellApart(widgetId)
                    Message(kind.icon, "Choose a repository", actionStartActivity(choose))
                }
                content == null -> Message(kind.icon, "Loading…", actionRunCallback<RefreshWidgets>())
                else -> Loaded(key, key.url(setup.webUrl), content)
            }
        }
    }
}

@Composable
private fun Loaded(key: WidgetKey, url: String, content: WidgetContent) {
    val size = LocalSize.current
    val problem = content.problem
    // Numbers say more than two words of a title.
    val isSmall = size.width < 200.dp && content.count != null
    if (problem == null && key.kind.layout == WidgetLayout.List && isSmall) return CountView(key, url, content.count.orEmpty())
    Column(GlanceModifier.fillMaxSize()) {
        Header(key, url, content)
        when {
            problem != null -> Message(WidgetIcon.Alert, problem, open(url))
            else -> when (key.kind.layout) {
                WidgetLayout.List -> ListView(key.kind, url, content)
                WidgetLayout.Tiles -> TilesView(content.tiles)
                WidgetLayout.Contributions -> content.contributions?.let { ContributionsView(it, url) }
                WidgetLayout.Streak -> content.contributions?.let { StreakView(it, url) }
                WidgetLayout.Repository -> RepositoryView(content)
            }
        }
    }
}

@Composable
private fun Header(key: WidgetKey, url: String, content: WidgetContent) {
    val theme = LocalWidgetTheme.current
    Row(GlanceModifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Row(
            GlanceModifier.defaultWeight().height(HEADER_HEIGHT).padding(start = 14.dp).clickable(open(url)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(key.kind.icon, WidgetTone.Muted)
            Spacer(GlanceModifier.width(8.dp))
            // With the icon, the name of the repository says enough.
            Text(key.repository ?: key.kind.title, GlanceModifier.defaultWeight(), theme.title, maxLines = 1)
            val count = content.count
            if (count != null) {
                Spacer(GlanceModifier.width(8.dp))
                Text(count, GlanceModifier.tileShape().padding(horizontal = 8.dp, vertical = 2.dp), theme.detail)
            }
        }
        // Small widgets need the room for their title, and shortcuts never change.
        if (LocalSize.current.width >= 180.dp && key.kind != WidgetKind.Shortcuts) {
            Box(GlanceModifier.size(HEADER_HEIGHT).clickable(actionRunCallback<RefreshWidgets>()), contentAlignment = Alignment.Center) {
                Icon(WidgetIcon.Sync, WidgetTone.Muted, description = "Refresh", size = 14)
            }
        } else {
            Spacer(GlanceModifier.width(14.dp))
        }
    }
}

@Composable
private fun CountView(key: WidgetKey, url: String, count: String) {
    val theme = LocalWidgetTheme.current
    Column(GlanceModifier.fillMaxSize().padding(14.dp).clickable(open(url)), verticalAlignment = Alignment.CenterVertically) {
        Icon(key.kind.icon, if (count == "0") WidgetTone.Muted else WidgetTone.Accent, size = 24)
        Text(count, style = theme.bigNumber, maxLines = 1)
        Text(key.repository ?: key.kind.title, style = theme.detail, maxLines = 2)
    }
}

@Composable
internal fun Message(icon: WidgetIcon, text: String, onClick: Action) {
    val theme = LocalWidgetTheme.current
    Column(
        GlanceModifier.fillMaxSize().padding(12.dp).clickable(onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, WidgetTone.Muted, size = 20)
        Spacer(GlanceModifier.height(6.dp))
        Text(text, style = theme.detail.copy(textAlign = TextAlign.Center), maxLines = 4)
    }
}

/** Pass a [description] when no text next to the icon says the same. */
@Composable
internal fun Icon(icon: WidgetIcon, tone: WidgetTone, description: String? = null, size: Int = 16) {
    val tint = ColorFilter.tint(LocalWidgetTheme.current.tone(tone))
    Image(ImageProvider(icon.drawable), description, GlanceModifier.size(size.dp), colorFilter = tint)
}

/** Opens an address of GitHub in the app. */
@Composable
internal fun open(url: String): Action =
    actionStartActivity(LocalContext.current.app().setAction(Intent.ACTION_VIEW).setData(Uri.parse(url)))

private fun Context.app() = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Android takes intents that only differ in their extras for the same. */
private fun Intent.tellApart(widgetId: Int) = addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setData(Uri.fromParts("widget", "$widgetId", null))

@Composable
private fun GlanceModifier.widgetShape(): GlanceModifier {
    val theme = LocalWidgetTheme.current
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        background(theme.background).cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        background(ImageProvider(R.drawable.widget_background), colorFilter = ColorFilter.tint(theme.background))
    }
}

/** A picture, because Android 11 and earlier can't round the corners of anything else. */
@Composable
internal fun GlanceModifier.tileShape() =
    background(ImageProvider(R.drawable.widget_tile), colorFilter = ColorFilter.tint(LocalWidgetTheme.current.tile))

internal val HEADER_HEIGHT = 44.dp
