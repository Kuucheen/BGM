package io.github.kuucheen.bettergithub.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.kuucheen.bettergithub.app.widgets.RepositoryPicker
import org.koin.android.ext.android.inject

/** Asks for the repository of a widget, before it is added and whenever the user wants another one. */
class ChooseRepositoryActivity : ComponentActivity() {
    private val host: AndroidWidgetHost by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Every app can start this activity, but only widgets of this one are known here.
        if (host.kindOf(id)?.needsRepository != true) return finish()
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Without an answer the launcher doesn't add the widget.
        setResult(RESULT_CANCELED, result)
        enableEdgeToEdge()
        setContent {
            RepositoryPicker(
                onChoose = { repository ->
                    host.choose(id, repository)
                    WidgetWorker.schedule(this)
                    WidgetWorker.refreshNow(this)
                    setResult(RESULT_OK, result)
                    finish()
                },
                onBack = ::finish,
            )
        }
    }

    companion object {
        fun intent(context: Context, widgetId: Int): Intent =
            Intent(context, ChooseRepositoryActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
    }
}
