package io.github.kuucheen.bettergithub.notifications

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.github.kuucheen.bettergithub.MainActivity
import io.github.kuucheen.bettergithub.core.data.AccountManager
import org.koin.android.ext.android.inject

/**
 * Opens what a notification is about with the account it belongs to, and marks it as read. It has no window and only passes
 * on to [MainActivity]. That one is open to all apps, so it must not accept accounts or threads itself; this one is not exported.
 */
internal class OpenAlertActivity : Activity() {
    private val accounts: AccountManager by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open(intent)
        finish()
    }

    private fun open(intent: Intent) {
        val accountId = intent.getStringExtra(ACCOUNT) ?: return
        val threadId = intent.getStringExtra(THREAD) ?: return
        // The user may have signed out while the notification was still there.
        if (accounts.state.value.accounts.none { it.id == accountId }) return
        if (accounts.state.value.activeId != accountId) accounts.switchTo(accountId)
        AlertOrder(AlertAction.Read, accountId, threadId).enqueue(this)
        startActivity(Intent(Intent.ACTION_VIEW, intent.data, this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    companion object {
        private const val ACCOUNT = "account"
        private const val THREAD = "thread"

        fun intent(context: Context, url: String, accountId: String, threadId: String): PendingIntent {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url), context, OpenAlertActivity::class.java)
                .putExtra(ACCOUNT, accountId)
                .putExtra(THREAD, threadId)
            return PendingIntent.getActivity(context, threadId.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}
