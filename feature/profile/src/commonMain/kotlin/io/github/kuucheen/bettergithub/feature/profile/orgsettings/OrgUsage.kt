@file:OptIn(ExperimentalSerializationApi::class)

package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import io.github.kuucheen.bettergithub.core.common.formatNumber
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/**
 * What an organization used in a month.
 *
 * Unlike the rest of the REST API, billing answers in camelCase, which only [JsonNames] can tell the parser.
 */
@Serializable
data class UsageSummary(@JsonNames("usageItems") val usageItems: List<UsageItem> = emptyList())

/** How much of one thing was used. Amounts are US dollars; [netAmount] is what the plan doesn't cover. */
@Serializable
data class UsageItem(
    val product: String,
    val sku: String,
    @JsonNames("unitType") val unitType: String = "",
    @JsonNames("grossQuantity") val grossQuantity: Double = 0.0,
    @JsonNames("grossAmount") val grossAmount: Double = 0.0,
    @JsonNames("netAmount") val netAmount: Double = 0.0,
) {
    /** `actions_macos` becomes `Actions macOS`. */
    val name: String get() = sku.split('_', ' ').joinToString(" ") { systemNames[it.lowercase()] ?: it }.replaceFirstChar(Char::uppercase)

    /** `1,250 minutes` */
    val quantity: String get() = "${formatNumber(grossQuantity.roundToLong())} ${unitNames[unitType.lowercase()] ?: unitType.lowercase()}"
}

private val systemNames = mapOf("linux" to "Linux", "macos" to "macOS", "windows" to "Windows")

private val unitNames = mapOf("gigabytehours" to "GB-hours", "gigabytes" to "GB", "user-months" to "user-months", "usermonths" to "user-months")

/** `$1,234.50`, with more digits for amounts below a cent, which are common here. */
internal fun formatDollars(amount: Double): String {
    val decimals = if (amount != 0.0 && abs(amount) < 0.01) 4 else 2
    var factor = 1L
    repeat(decimals) { factor *= 10 }
    val scaled = (abs(amount) * factor).roundToLong()
    return (if (amount < 0) "-$" else "$") + formatNumber(scaled / factor) + "." + (scaled % factor).toString().padStart(decimals, '0')
}
