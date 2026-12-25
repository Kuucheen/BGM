package io.github.kuucheen.bettergithub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/** Signs in through the read-only proxy in `tools/`, so the app can be tried out without a token. See AGENTS.md. */
class ProxySignInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        MainScope().launch {
            runCatching { KoinPlatform.getKoin().get<AccountManager>().signIn(proxy, token = "read-only") }
                .onSuccess { Log.i(TAG, "Signed in") }
                .onFailure { Log.w(TAG, "Is the proxy running and forwarded with adb reverse?", it) }
            pending.finish()
        }
    }

    private companion object {
        const val TAG = "ProxySignIn"
        const val ADDRESS = "http://127.0.0.1:8787"
        val proxy = GitHubHost(webUrl = "https://github.com", apiUrl = ADDRESS, graphqlUrl = "$ADDRESS/graphql", uploadUrl = ADDRESS)
    }
}
