package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minusMonth
import kotlinx.datetime.number
import kotlinx.datetime.plusMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import kotlinx.serialization.Serializable

@Serializable
private data class UserLogin(val login: String)

/** GitHub keeps this many months. */
private const val HISTORY_MONTHS = 24

internal class BillingModel(private val github: GitHubClient) : ScreenModel() {
    /** GitHub bills by UTC days. */
    val currentMonth: YearMonth = Clock.System.now().toLocalDateTime(TimeZone.UTC).date.yearMonth
    private val firstMonth = (1 until HISTORY_MONTHS).fold(currentMonth) { month, _ -> month.minusMonth() }

    private val _month = MutableStateFlow(currentMonth)
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    /** Null if GitHub doesn't tell this account or token about its usage. */
    val usage: Loader<List<ProductUsage>?> = freshLoader { load(_month.value) }

    fun canGoBack(month: YearMonth): Boolean = month > firstMonth

    fun canGoForward(month: YearMonth): Boolean = month < currentMonth

    fun showPrevious() = show(_month.value.minusMonth())

    fun showNext() = show(_month.value.plusMonth())

    private fun show(month: YearMonth) {
        _month.value = month
        usage.refresh()
    }

    private suspend fun load(month: YearMonth): List<ProductUsage>? {
        val login = github.get<UserLogin>("/user").login
        val response = try {
            github.get<UsageReport>("/users/$login/settings/billing/usage", "year" to month.year, "month" to month.month.number)
        } catch (_: GitHubException.NotFound) {
            return null
        } catch (_: GitHubException.Forbidden) {
            return null
        }
        return summarize(response.usageItems, month.numberOfDays)
    }
}
