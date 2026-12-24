package io.github.kuucheen.bettergithub.feature.settings

import io.github.kuucheen.bettergithub.core.common.formatNumber
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

/** The usage of an account. Unlike the rest of the REST API, billing answers in camelCase, which only [JsonNames] can tell the parser. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class UsageReport(@JsonNames("usageItems") val usageItems: List<UsageItem> = emptyList())

/** What was used of one thing on one day. Amounts are US dollars; [netAmount] is what the plan doesn't cover. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal data class UsageItem(
    val date: String,
    val product: String,
    val sku: String,
    val quantity: Double,
    @JsonNames("unitType") val unitType: String,
    @JsonNames("grossAmount") val grossAmount: Double,
    @JsonNames("netAmount") val netAmount: Double = 0.0,
) {
    /** The date is `2026-12-24`, sometimes followed by a time. */
    val day: Int? get() = date.take(10).substringAfterLast('-').toIntOrNull()
}

/** The sum of all [UsageItem]s of one SKU, such as minutes on Linux runners. */
internal data class SkuUsage(val name: String, val quantity: Double, val unit: String, val gross: Double)

internal data class ProductUsage(
    val name: String,
    val skus: List<SkuUsage>,
    val gross: Double,
    val net: Double,
    /** The gross amount of every day, starting with the first of the month. */
    val daily: List<Double>,
)

/** Adds up a month by product, the most expensive first. */
internal fun summarize(items: List<UsageItem>, daysInMonth: Int): List<ProductUsage> =
    items.groupBy { it.product.lowercase() }.map { (product, ofProduct) ->
        val daily = DoubleArray(daysInMonth)
        ofProduct.forEach { item -> item.day?.takeIf { it in 1..daysInMonth }?.let { daily[it - 1] += item.grossAmount } }
        ProductUsage(
            name = readableName(product),
            skus = ofProduct.groupBy { skuName(it.sku, product) to readableUnit(it.unitType) }.map { (key, ofSku) ->
                SkuUsage(key.first, ofSku.sumOf { it.quantity }, key.second, ofSku.sumOf { it.grossAmount })
            }.sortedByDescending { it.gross },
            gross = ofProduct.sumOf { it.grossAmount },
            net = ofProduct.sumOf { it.netAmount },
            daily = daily.toList(),
        )
    }.sortedByDescending { it.gross }

/** `actions_linux` of the product `actions` becomes `Linux`. */
private fun skuName(sku: String, product: String): String {
    val name = sku.lowercase().replace('_', ' ')
    return readableName(name.removePrefix(product.replace('_', ' ')).trim().ifEmpty { name })
}

private val ACRONYMS = setOf("ai", "arm", "gb", "gpu", "lfs")

private fun readableName(text: String): String = text.replace('_', ' ').split(' ').filter { it.isNotEmpty() }
    .mapIndexed { index, word ->
        when {
            word in ACRONYMS -> word.uppercase()
            word == "macos" -> "macOS"
            index == 0 -> word.replaceFirstChar(Char::uppercase)
            else -> word
        }
    }.joinToString(" ")

private fun readableUnit(unit: String): String = when (unit.lowercase().filter { it.isLetter() }) {
    "gigabytehours" -> "GB-hours"
    "gigabytes" -> "GB"
    "gigabytemonths" -> "GB-months"
    "usermonths" -> "user-months"
    else -> unit.lowercase().replace('_', ' ')
}

/** Two decimals, or more for amounts below a cent, which are common here. */
internal fun formatDollars(amount: Double): String {
    val decimals = if (amount != 0.0 && abs(amount) < 0.01) 4 else 2
    return "$" + fixed(amount, decimals)
}

internal fun formatQuantity(quantity: Double): String {
    val rounded = quantity.roundToLong()
    return if (quantity >= 1000 || quantity == rounded.toDouble()) formatNumber(rounded) else fixed(quantity, 2).trimEnd('0').trimEnd('.')
}

private fun fixed(value: Double, decimals: Int): String {
    var factor = 1L
    repeat(decimals) { factor *= 10 }
    val scaled = (abs(value) * factor).roundToLong()
    val sign = if (value < 0 && scaled > 0) "-" else ""
    return "$sign${formatNumber(scaled / factor)}.${(scaled % factor).toString().padStart(decimals, '0')}"
}
