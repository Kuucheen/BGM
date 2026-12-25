package io.github.kuucheen.bettergithub.feature.notifications.settings

import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPlatform
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences
import io.github.kuucheen.bettergithub.feature.notifications.background.NotificationPreferences.Companion.set
import io.github.kuucheen.bettergithub.feature.notifications.background.SeenThreads

/** Settings of system notifications. [platform] is null where the app can't show any. */
internal class NotificationSettingsModel(
    val preferences: NotificationPreferences,
    val platform: NotificationPlatform?,
    val accounts: AccountManager,
    private val seen: SeenThreads,
) : ScreenModel() {
    fun setEnabled(enabled: Boolean) {
        if (enabled) accounts.state.value.accounts.forEach { seen.forget(it.id) }
        preferences.enabled.value = enabled
        platform?.updateSchedule()
        if (enabled) platform?.requestPermission()
    }

    fun setInterval(minutes: Int) {
        preferences.intervalMinutes.value = minutes
        platform?.updateSchedule()
    }

    fun setCategory(category: ReasonCategory, wanted: Boolean) {
        if (category == ReasonCategory.Watching) {
            preferences.participatingOnly.value = !wanted
        } else {
            preferences.mutedCategories.set(category.name, present = !wanted)
        }
    }

    fun setAccount(account: Account, wanted: Boolean) {
        if (wanted) seen.forget(account.id)
        preferences.mutedAccounts.set(account.id, present = !wanted)
    }

    fun <T> set(preference: Preference<T>, value: T) {
        preference.value = value
    }
}
