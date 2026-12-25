package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.profile.overview.fullName
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** GitHub keeps this many months. */
private const val HISTORY_MONTHS = 24

class BillingSettingsModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    /** GitHub bills by UTC days. Months are represented by their first day. */
    private val currentMonth = Clock.System.now().toLocalDateTime(TimeZone.UTC).date.let { LocalDate(it.year, it.month, 1) }
    private val firstMonth = currentMonth.minus(HISTORY_MONTHS - 1, DateTimeUnit.MONTH)

    private val _month = MutableStateFlow(currentMonth)
    val month: StateFlow<LocalDate> = _month.asStateFlow()

    val usage: Loader<UsageSummary> = freshLoader {
        val month = _month.value
        github.get("/organizations/$org/settings/billing/usage/summary", "year" to month.year, "month" to month.month.number)
    }

    fun canShow(month: LocalDate): Boolean = month in firstMonth..currentMonth

    fun show(month: LocalDate) {
        _month.value = month
        usage.refresh()
    }
}

@Composable
internal fun BillingSettings(org: String, model: BillingSettingsModel = koinViewModel { parametersOf(org) }) {
    val month by model.month.collectAsStateWithLifecycle()
    OrgSettingsPage(org, OrgSettingsSection.Billing, model) {
        MonthPicker(month, model)
        Divider()
        LoadContent(model.usage, placeholder = { CardsPlaceholder() }) { usage ->
            SettingsColumn {
                val items = usage.usageItems.filter { it.grossQuantity > 0 }
                if (items.isEmpty()) Blankslate("Nothing used in ${month.month.fullName}", icon = Octicons.CreditCard24) else Totals(items)
                items.groupBy { it.product }.forEach { (product, ofProduct) ->
                    SettingsCard(product.replaceFirstChar(Char::uppercase), ofProduct.sortedByDescending { it.grossAmount }) { UsageRow(it) }
                }
                SettingsCard("More on the web") { WebsiteRow("Plan, payment and budgets", org, OrgSettingsSection.Billing.path) }
            }
        }
    }
}

@Composable
private fun MonthPicker(month: LocalDate, model: BillingSettingsModel) {
    val previous = month.minus(1, DateTimeUnit.MONTH)
    val next = month.plus(1, DateTimeUnit.MONTH)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Octicons.ChevronLeft16, "Previous month", { model.show(previous) }, enabled = model.canShow(previous), iconSize = 16.dp)
        Text("${month.month.fullName} ${month.year}", Modifier.weight(1f), style = PrimerTheme.typography.titleSmall, textAlign = TextAlign.Center)
        IconButton(Octicons.ChevronRight16, "Next month", { model.show(next) }, enabled = model.canShow(next), iconSize = 16.dp)
    }
}

@Composable
private fun Totals(items: List<UsageItem>) {
    val gross = items.sumOf { it.grossAmount }
    val net = items.sumOf { it.netAmount }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        MutedText("To pay for usage")
        Text(formatDollars(net), style = PrimerTheme.typography.titleLarge)
        MutedText("${formatDollars(gross)} used, ${formatDollars(gross - net)} of it included in the plan. Subscriptions are billed separately.")
    }
}

@Composable
private fun UsageRow(item: UsageItem) = ActionListItem(item.name, description = item.quantity, trailing = { Text(formatDollars(item.grossAmount)) })
