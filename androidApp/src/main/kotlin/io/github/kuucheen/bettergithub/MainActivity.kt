package io.github.kuucheen.bettergithub

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.kuucheen.bettergithub.app.App
import io.github.kuucheen.bettergithub.app.appColors

/** Every app can start this activity, so nothing in an intent may do more than open a page. */
class MainActivity : ComponentActivity() {
    private var incomingUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        incomingUrl = if (savedInstanceState == null) intent.gitHubUrl() else savedInstanceState.getString(INCOMING_URL)
        setContent {
            val isDark = appColors().isDark
            LaunchedEffect(isDark) {
                val bars = if (isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            App(incomingUrl) { incomingUrl = null }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUrl = intent.gitHubUrl()
    }

    /** A link stays here until somebody has signed in, which can take the user to the browser and back. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(INCOMING_URL, incomingUrl)
    }

    private fun Intent.gitHubUrl(): String? = when {
        // Android repeats the last intent when somebody returns through the recent apps after closing the app.
        flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
        action == Intent.ACTION_VIEW -> dataString?.takeIf { webAddress.matchesAt(it, 0) }
        action == Intent.ACTION_SEND -> getStringExtra(Intent.EXTRA_TEXT)?.let { webAddress.find(it)?.value }
        else -> null
    }

    private companion object {
        const val INCOMING_URL = "incoming_url"
        val webAddress = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    }
}
