package io.github.kuucheen.bettergithub.feature.issues.milestones

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.MilestoneState
import io.github.kuucheen.bettergithub.feature.issues.graphql.fragment.MilestoneDetails
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn

@Immutable
data class Milestone(
    val id: String,
    val number: Int,
    val title: String,
    val description: String,
    val descriptionHtml: String,
    val isClosed: Boolean,
    val dueOn: LocalDate?,
    val closedAt: Instant?,
    val updatedAt: Instant,
    val openCount: Int,
    val closedCount: Int,
    /** Between 0 and 1. */
    val progress: Float,
    val url: String,
) {
    val isPastDue: Boolean get() = !isClosed && dueOn != null && dueOn < Clock.System.todayIn(TimeZone.currentSystemDefault())
}

internal fun MilestoneDetails.toMilestone() = Milestone(
    id = id,
    number = number,
    title = title,
    description = description.orEmpty(),
    descriptionHtml = descriptionHTML.orEmpty(),
    isClosed = state == MilestoneState.CLOSED,
    // Due dates have no time zone. GitHub sends the start of the day in California, which is the same day in UTC.
    dueOn = dueOn?.toLocalDateTime(TimeZone.UTC)?.date,
    closedAt = closedAt,
    updatedAt = updatedAt,
    openCount = openIssueCount,
    closedCount = closedIssueCount,
    progress = (progressPercentage / 100).toFloat(),
    url = url,
)
