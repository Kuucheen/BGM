package io.github.kuucheen.bettergithub.feature.profile.overview

import io.github.kuucheen.bettergithub.feature.profile.graphql.fragment.StatusFields
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

/** What the user enters to set their status. */
data class StatusDraft(
    val emoji: String = "",
    val message: String = "",
    val isBusy: Boolean = false,
    val expiry: StatusExpiry = StatusExpiry.Never,
    /** Only members of this organization see the status. */
    val organizationId: String? = null,
    /** When the status that is being changed ends anyway. It stays like that until the user picks an [expiry]. */
    val expiresAt: Instant? = null,
) {
    val isEmpty: Boolean get() = emoji.isBlank() && message.isBlank() && !isBusy
}

/** The suggestions of github.com. */
internal val suggestedStatuses = listOf(
    StatusDraft("🌴", "On vacation"),
    StatusDraft("🤒", "Out sick"),
    StatusDraft("🏠", "Working from home"),
    StatusDraft("🎯", "Focusing"),
)

enum class StatusExpiry(val title: String) {
    Never("Never"),
    HalfHour("In 30 minutes"),
    Hour("In 1 hour"),
    FourHours("In 4 hours"),
    Today("After today"),
    Week("After this week"),
    ;

    fun at(now: Instant, zone: TimeZone): Instant? {
        val today = now.toLocalDateTime(zone).date
        return when (this) {
            Never -> null
            HalfHour -> now + 30.minutes
            Hour -> now + 1.hours
            FourHours -> now + 4.hours
            Today -> today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
            Week -> today.plus(8 - today.dayOfWeek.isoDayNumber, DateTimeUnit.DAY).atStartOfDayIn(zone)
        }
    }
}

/** The emoji inside GitHub's markup. Its own ones, such as `:octocat:`, are images and stay a name. */
internal fun StatusFields.emojiText(): String? {
    val characters = emojiHTML.orEmpty().replace(Regex("<[^>]*>"), "").trim()
    return characters.ifEmpty { emoji }?.ifBlank { null }
}
