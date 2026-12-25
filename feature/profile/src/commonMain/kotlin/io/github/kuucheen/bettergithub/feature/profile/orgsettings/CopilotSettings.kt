package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.UserRow
import io.github.kuucheen.bettergithub.core.ui.UserSummary
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class CopilotSubscription(
    val seatBreakdown: Seats = Seats(),
    val planType: String = "business",
    val seatManagementSetting: String = "",
    val publicCodeSuggestions: String = "",
    val ideChat: String = "",
    val platformChat: String = "",
    val cli: String = "",
) {
    @Serializable
    data class Seats(
        val total: Int = 0,
        val activeThisCycle: Int = 0,
        val inactiveThisCycle: Int = 0,
        val pendingInvitation: Int = 0,
        val pendingCancellation: Int = 0,
    )
}

@Serializable
data class CopilotSeat(
    val assignee: Assignee? = null,
    val lastActivityAt: Instant? = null,
    val lastActivityEditor: String? = null,
    val pendingCancellationDate: String? = null,
    val createdAt: Instant,
) {
    @Serializable
    data class Assignee(val login: String, val avatarUrl: String)

    val activity: String
        get() = when {
            pendingCancellationDate != null -> "Ends on $pendingCancellationDate"
            lastActivityAt == null -> "Never used it · has a seat since ${createdAt.formatDate()}"
            else -> listOfNotNull("Last used ${lastActivityAt.relativeTime()}", lastActivityEditor?.substringBefore('/')).joinToString(" · ")
        }
}

class CopilotSettingsModel(org: String, github: GitHubClient) : ScreenModel() {
    /** Null if the organization doesn't pay for Copilot. */
    val subscription: Loader<CopilotSubscription?> = freshLoader {
        try {
            github.get<CopilotSubscription>("/orgs/$org/copilot/billing")
        } catch (_: GitHubException.NotFound) {
            null
        }
    }

    val seats: Pager<CopilotSeat> =
        pager({ it.assignee?.login ?: it.createdAt }) { cursor -> github.getPage("/orgs/$org/copilot/billing/seats", cursor, itemsKey = "seats") }
}

@Composable
internal fun CopilotSettings(org: String, model: CopilotSettingsModel = koinViewModel { parametersOf(org) }) {
    OrgSettingsPage(org, OrgSettingsSection.Copilot, model) {
        LoadContent(model.subscription) { subscription ->
            if (subscription == null) {
                val description = "$org doesn't provide Copilot to its members, or you may not see it."
                NotAvailable(org, OrgSettingsSection.Copilot, "No Copilot subscription", description)
            } else {
                PagedList(
                    pager = model.seats,
                    key = { it.assignee?.login ?: "${it.createdAt}" },
                    header = {
                        item(key = "subscription") { Subscription(org, subscription) }
                        item(key = "seats") { SectionHeader("Seats", count = subscription.seatBreakdown.total) }
                    },
                    empty = { MutedText("Nobody has a seat.", Modifier.padding(16.dp)) },
                ) { seat -> seat.assignee?.let { UserRow(UserSummary(it.login, null, it.avatarUrl, seat.activity)) } }
            }
        }
    }
}

@Composable
private fun Subscription(org: String, subscription: CopilotSubscription) {
    val seats = subscription.seatBreakdown
    val usage = listOf(
        "Used in this billing cycle" to seats.activeThisCycle,
        "Not used in this billing cycle" to seats.inactiveThisCycle,
        "Invited" to seats.pendingInvitation,
        "Ending with this billing cycle" to seats.pendingCancellation,
    ).filterIndexed { index, (_, count) -> index < 2 || count > 0 }
    val policies = listOf(
        "Suggestions matching public code" to subscription.publicCodeSuggestions,
        "Copilot Chat in the IDE" to subscription.ideChat,
        "Copilot Chat on github.com" to subscription.platformChat,
        "Copilot CLI" to subscription.cli,
    ).filter { it.second.isNotEmpty() }
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(24.dp)) {
        SettingsCard("GitHub Copilot ${subscription.planType.replaceFirstChar(Char::uppercase)}", usage) { (text, count) ->
            ValueRow(text, formatNumber(count))
        }
        SettingsCard("Access and policies") {
            val access = when (subscription.seatManagementSetting) {
                "assign_all" -> "All members"
                "assign_selected" -> "Selected members"
                "disabled" -> "Nobody"
                else -> "Not decided"
            }
            ValueRow("Who has access", access)
            Divider()
            policies.forEach { (text, value) ->
                ValueRow(text, policyName(value))
                Divider()
            }
            WebsiteRow("Change access and policies", org, OrgSettingsSection.Copilot.path)
        }
    }
}

private fun policyName(value: String): String = when (value) {
    "allow", "enabled" -> "Allowed"
    "block" -> "Blocked"
    "disabled" -> "Disabled"
    else -> "Not decided"
}
