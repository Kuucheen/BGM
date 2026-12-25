package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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

    private val usage = mutableMapOf<YearMonth, Loader<List<ProductUsage>?>>()

    /**
     * What was used in [month], or null if GitHub doesn't tell this account or token about it. Every month has a loader of
     * its own, so that the numbers of one are never shown under the name of another.
     */
    fun usageOf(month: YearMonth): Loader<List<ProductUsage>?> = usage.getOrPut(month) { freshLoader { load(month) } }

    fun canGoBack(month: YearMonth): Boolean = month > firstMonth

    fun canGoForward(month: YearMonth): Boolean = month < currentMonth

    fun showPrevious() = _month.update { if (canGoBack(it)) it.minusMonth() else it }

    fun showNext() = _month.update { if (canGoForward(it)) it.plusMonth() else it }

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
