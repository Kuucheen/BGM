package io.github.kuucheen.bettergithub.feature.notifications.background

import io.github.kuucheen.bettergithub.core.data.AppSettings
import io.github.kuucheen.bettergithub.core.data.Preference
import io.github.kuucheen.bettergithub.feature.notifications.Reason
import io.github.kuucheen.bettergithub.feature.notifications.ReasonCategory
import kotlin.time.Instant
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Which notifications of GitHub become system notifications, and when. */
class NotificationPreferences(settings: AppSettings) {
    val enabled = settings.notificationsEnabled
    val participatingOnly = settings.notificationsParticipatingOnly
    val intervalMinutes = settings.notificationsIntervalMinutes
    val quietHours = settings.boolean("notifications_quiet_hours", false)

    /** Minutes since midnight. */
    val quietFrom = settings.int("notifications_quiet_from", 22 * 60)
    val quietUntil = settings.int("notifications_quiet_until", 7 * 60)

    /** Names of [ReasonCategory] entries and ids of accounts, separated by commas. */
    val mutedCategories = settings.string("notifications_muted_categories", "")
    val mutedAccounts = settings.string("notifications_muted_accounts", "")

    /** The user was asked in the inbox and doesn't want system notifications. */
    val offerDeclined = settings.boolean("notifications_offer_declined", false)

    fun isMuted(accountId: String) = accountId in mutedAccounts.value.entries()

    fun wants(reason: Reason): Boolean =
        if (reason.category == ReasonCategory.Watching) !participatingOnly.value else reason.category.name !in mutedCategories.value.entries()

    fun isQuiet(now: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): Boolean =
        quietHours.value && now.toLocalDateTime(zone).time.isBetween(quietFrom.value, quietUntil.value)

    companion object {
        /** Android runs periodic work every 15 minutes at most. */
        val intervals = listOf(15, 30, 60, 120, 240, 720)

        fun Preference<String>.set(entry: String, present: Boolean) {
            val others = value.entries() - entry
            value = (if (present) others + entry else others).joinToString(",")
        }

        fun String.entries(): Set<String> = split(',').filter { it.isNotEmpty() }.toSet()
    }
}

/** Quiet hours usually span midnight, so [from] can be later than [until]. */
internal fun LocalTime.isBetween(from: Int, until: Int): Boolean {
    val minute = hour * 60 + minute
    return if (from <= until) minute in from..<until else minute >= from || minute < until
}
