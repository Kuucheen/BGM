package io.github.kuucheen.bettergithub.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import kotlinx.datetime.YearMonth
import org.koin.compose.viewmodel.koinViewModel

private val YearMonth.monthName: String get() = month.name.lowercase().replaceFirstChar(Char::uppercase)

@Composable
internal fun BillingScreen(model: BillingModel = koinViewModel()) {
    val navigator = LocalNavigator.current
    val month by model.month.collectAsStateWithLifecycle()
    val openWebsite: () -> Unit = { navigator.webUrl(Route.Billing)?.let(navigator::openInBrowser) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Billing and usage", onBack = navigator::back) {
            IconButton(Octicons.LinkExternal16, "Plan, payment and budgets on the website", openWebsite, iconSize = 18.dp)
        }
        MonthPicker(month, model)
        Divider()
        LoadContent(model.usageOf(month), Modifier.weight(1f)) { products ->
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                when {
                    products == null -> Blankslate(
                        "Usage isn't available",
                        description = "GitHub doesn't share it for this account, or your token lacks the permission “user”.",
                        icon = Octicons.CreditCard24,
                    ) { Button("Open on the website", openWebsite, trailingIcon = Octicons.LinkExternal16) }
                    products.isEmpty() -> Blankslate("Nothing used in ${month.monthName}", icon = Octicons.CreditCard24)
                    else -> {
                        Totals(products)
                        products.forEach { ProductCard(it, month) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthPicker(month: YearMonth, model: BillingModel) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(Octicons.ChevronLeft16, "Previous month", model::showPrevious, enabled = model.canGoBack(month), iconSize = 16.dp)
        Text(
            "${month.monthName} ${month.year}",
            Modifier.weight(1f),
            style = PrimerTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        IconButton(Octicons.ChevronRight16, "Next month", model::showNext, enabled = model.canGoForward(month), iconSize = 16.dp)
    }
}

@Composable
private fun Totals(products: List<ProductUsage>) {
    val muted = PrimerTheme.colors.foreground.muted
    val gross = products.sumOf { it.gross }
    val net = products.sumOf { it.net }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("To pay for usage", color = muted)
        Text(formatDollars(net), style = PrimerTheme.typography.titleLarge)
        Text(
            "You used ${formatDollars(gross)} worth. ${formatDollars(gross - net)} of it is included in your plan. Subscriptions are billed separately.",
            style = PrimerTheme.typography.bodySmall,
            color = muted,
        )
    }
}

@Composable
private fun ProductCard(product: ProductUsage, month: YearMonth) {
    val muted = PrimerTheme.colors.foreground.muted
    BorderBox(
        header = {
            Text(product.name, Modifier.weight(1f), style = PrimerTheme.typography.titleSmall)
            Text(formatDollars(product.gross), style = PrimerTheme.typography.titleSmall)
        },
    ) {
        if (product.gross > 0) {
            DailyChart(product.daily, month.monthName, Modifier.padding(16.dp))
            Divider()
        }
        product.skus.forEach { sku ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(sku.name)
                    Text("${formatQuantity(sku.quantity)} ${sku.unit}", style = PrimerTheme.typography.bodySmall, color = muted)
                }
                Text(formatDollars(sku.gross))
            }
        }
    }
}
