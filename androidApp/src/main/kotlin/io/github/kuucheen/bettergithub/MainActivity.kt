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
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.notifications.AlertAction
import io.github.kuucheen.bettergithub.notifications.AlertOrder
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val accounts: AccountManager by inject()
    private var incomingUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) open(intent)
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
        open(intent)
    }

    private fun open(intent: Intent) {
        incomingUrl = intent.gitHubUrl()
        // Notifications also say which account they are for, and opening one reads it.
        val accountId = intent.getStringExtra(EXTRA_ACCOUNT) ?: return
        accounts.switchTo(accountId)
        intent.getStringExtra(EXTRA_THREAD)?.let { AlertOrder(AlertAction.Read, accountId, it).enqueue(this) }
    }

    private fun Intent.gitHubUrl(): String? = when (action) {
        Intent.ACTION_VIEW -> dataString
        Intent.ACTION_SEND -> getStringExtra(Intent.EXTRA_TEXT)?.let { Regex("""https?://\S+""").find(it)?.value }
        else -> null
    }

    companion object {
        const val EXTRA_ACCOUNT = "account"
        const val EXTRA_THREAD = "thread"
    }
}
