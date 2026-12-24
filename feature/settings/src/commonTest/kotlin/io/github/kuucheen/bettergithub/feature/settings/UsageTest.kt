package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import kotlin.test.Test
import kotlin.test.assertEquals

class UsageTest {
    private fun item(date: String, product: String, sku: String, quantity: Double, gross: Double, net: Double = 0.0, unit: String = "Minutes") =
        UsageItem(date, product, sku, quantity, unit, gross, net)

    @Test
    fun addsUpByProductAndSku() {
        val products = summarize(
            listOf(
                item("2026-12-01", "Actions", "Actions Linux", 100.0, 0.6),
                item("2026-12-03T00:00:00Z", "actions", "actions_linux", 50.0, 0.3),
                item("2026-12-03", "Actions", "Actions macOS", 10.0, 0.62, net = 0.1),
                item("2026-12-31", "Copilot", "Copilot Premium Request", 25.0, 1.0, unit = "Requests"),
                item("2026-12-02", "Git_LFS", "git_lfs_storage", 2.5, 0.01, unit = "GigabyteHours"),
            ),
            daysInMonth = 31,
        )
        assertEquals(listOf("Actions", "Copilot", "Git LFS"), products.map { it.name })
        val actions = products.first()
        assertEquals("$1.52", formatDollars(actions.gross))
        assertEquals("$0.10", formatDollars(actions.net))
        assertEquals(listOf("Linux" to 150.0, "macOS" to 10.0), actions.skus.map { it.name to it.quantity })
        assertEquals(31, actions.daily.size)
        assertEquals("$0.92", formatDollars(actions.daily[2]))
        assertEquals("Premium request", products[1].skus.single().name)
        assertEquals("GB-hours", products[2].skus.single().unit)
    }

    @Test
    fun readsTheCamelCaseOfBilling() {
        val json = """{"usageItems":[{"date":"2026-12-01","product":"Actions","sku":"Actions Linux","quantity":100,"unitType":"minutes",
            "pricePerUnit":0.006,"grossAmount":0.6,"discountAmount":0.5,"netAmount":0.1,"repositoryName":"a/b"}]}"""
        val expected = item("2026-12-01", "Actions", "Actions Linux", 100.0, 0.6, net = 0.1, unit = "minutes")
        assertEquals(listOf(expected), GitHubClient.json.decodeFromString<UsageReport>(json).usageItems)
    }

    @Test
    fun formatsAmounts() {
        assertEquals("$0.00", formatDollars(0.0))
        assertEquals("$0.0060", formatDollars(0.006))
        assertEquals("$1,234.50", formatDollars(1234.5))
        assertEquals("$-0.50", formatDollars(-0.5))
        assertEquals("2.5", formatQuantity(2.5))
        assertEquals("3,000", formatQuantity(3000.0))
        assertEquals("1,235", formatQuantity(1234.6))
    }
}
