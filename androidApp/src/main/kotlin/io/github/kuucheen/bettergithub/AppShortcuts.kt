package io.github.kuucheen.bettergithub

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import io.github.kuucheen.bettergithub.core.data.Account

/** The menu of the app's icon. Set at runtime because the addresses depend on the account and make no sense without one. */
internal object AppShortcuts {
    private enum class Shortcut(val title: String, val path: String, @param:DrawableRes val icon: Int) {
        Search("Search", "search", R.drawable.ic_shortcut_search),
        Inbox("Notifications", "notifications", R.drawable.ic_shortcut_inbox),
        Issues("Issues", "issues", R.drawable.ic_shortcut_issues),
        Pulls("Pull requests", "pulls", R.drawable.ic_shortcut_pulls),
    }

    fun update(context: Context, account: Account?) {
        if (account == null) return ShortcutManagerCompat.removeAllDynamicShortcuts(context)
        // They belong to one launcher icon and disappear together with it.
        val launcherEntry = LauncherIcon.entry(context, LauncherIcon.current(context))
        val shortcuts = Shortcut.entries.mapIndexed { index, shortcut ->
            ShortcutInfoCompat.Builder(context, shortcut.name)
                .setActivity(launcherEntry)
                .setShortLabel(shortcut.title)
                .setIcon(IconCompat.createWithResource(context, shortcut.icon))
                .setIntent(Intent(Intent.ACTION_VIEW, Uri.parse("${account.host.webUrl}/${shortcut.path}"), context, MainActivity::class.java))
                .setRank(index)
                .build()
        }
        ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
    }
}
