package io.github.kuucheen.bettergithub.core.common

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** Formats counts the way github.com does: `999`, `1.2k`, `45k`, `3.4m`. */
fun formatCount(count: Int): String = formatCount(count.toLong())

fun formatCount(count: Long): String {
    fun short(value: Double, unit: String): String {
        val tenths = (value * 10).toLong()
        return if (tenths >= 1000 || tenths % 10 == 0L) "${tenths / 10}$unit" else "${tenths / 10}.${tenths % 10}$unit"
    }
    return when {
        abs(count) < 1_000 -> count.toString()
        abs(count) < 1_000_000 -> short(count / 1_000.0, "k")
        else -> short(count / 1_000_000.0, "m")
    }
}

/** `1234567` becomes `1,234,567`. */
fun formatNumber(count: Int): String = formatNumber(count.toLong())

fun formatNumber(count: Long): String {
    val digits = abs(count).toString().reversed().chunked(3).joinToString(",").reversed()
    return if (count < 0) "-$digits" else digits
}

/** Formats a byte size: `512 Bytes`, `1.5 KB`, `20 MB`. */
fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return if (bytes == 1L) "1 Byte" else "$bytes Bytes"
    var value = bytes.toDouble()
    val units = listOf("KB", "MB", "GB", "TB")
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    val tenths = (value * 10).roundToInt()
    return if (tenths % 10 == 0) "${tenths / 10} ${units[unit]}" else "${tenths / 10}.${tenths % 10} ${units[unit]}"
}

/** Long relative time as on github.com: `now`, `5 minutes ago`, `yesterday`, `3 weeks ago`, `on Jan 4, 2025`. */
fun Instant.relativeTime(now: Instant = Clock.System.now()): String {
    val elapsed = now - this
    return when {
        // Clocks are never exactly the same, so what was just sent can seem to come from the future.
        elapsed <= (-1).minutes -> "in ${(-elapsed).longUnit()}"
        elapsed < 10.seconds -> "now"
        elapsed.inWholeDays == 1L -> "yesterday"
        elapsed.inWholeDays < 30 -> "${elapsed.longUnit()} ago"
        else -> "on ${formatDate(now)}"
    }
}

/** Compact relative time for lists: `5m`, `3h`, `2d`, `4w`, `7mo`, `2y`. */
fun Instant.shortRelativeTime(now: Instant = Clock.System.now()): String {
    val elapsed = (now - this).absoluteValue
    return when {
        elapsed.inWholeMinutes < 1 -> "now"
        elapsed.inWholeHours < 1 -> "${elapsed.inWholeMinutes}m"
        elapsed.inWholeDays < 1 -> "${elapsed.inWholeHours}h"
        elapsed.inWholeDays < 7 -> "${elapsed.inWholeDays}d"
        elapsed.inWholeDays < 30 -> "${elapsed.inWholeDays / 7}w"
        elapsed.inWholeDays < 365 -> "${elapsed.inWholeDays / 30}mo"
        else -> "${elapsed.inWholeDays / 365}y"
    }
}

private fun Duration.longUnit(): String {
    fun unit(value: Long, name: String) = if (value == 1L) "1 $name" else "$value ${name}s"
    return when {
        inWholeMinutes < 1 -> unit(inWholeSeconds, "second")
        inWholeHours < 1 -> unit(inWholeMinutes, "minute")
        inWholeDays < 1 -> unit(inWholeHours, "hour")
        inWholeDays < 7 -> unit(inWholeDays, "day")
        else -> unit(inWholeDays / 7, "week")
    }
}

/** `Jan 4`, or `Jan 4, 2024` when the year differs from the current one. */
fun Instant.formatDate(now: Instant = Clock.System.now(), alwaysShowYear: Boolean = false): String {
    val zone = TimeZone.currentSystemDefault()
    val date = toLocalDateTime(zone)
    val base = "${MONTHS[date.month.number - 1]} ${date.day}"
    return if (alwaysShowYear || date.year != now.toLocalDateTime(zone).year) "$base, ${date.year}" else base
}

/** `Jan 4, 2024, 14:05`. */
fun Instant.formatDateTime(): String {
    val date: LocalDateTime = toLocalDateTime(TimeZone.currentSystemDefault())
    val time = "${date.hour.toString().padStart(2, '0')}:${date.minute.toString().padStart(2, '0')}"
    return "${MONTHS[date.month.number - 1]} ${date.day}, ${date.year}, $time"
}

/** Run and job durations: `12s`, `3m 4s`, `1h 2m 3s`. */
fun Duration.formatShort(): String {
    val total = inWholeSeconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return buildList {
        if (hours > 0) add("${hours}h")
        if (minutes > 0 || hours > 0) add("${minutes}m")
        add("${seconds}s")
    }.joinToString(" ")
}

/** `plural(1, "commit")` is `1 commit`, `plural(1200, "commit")` is `1,200 commits`. */
fun plural(count: Int, singular: String, plural: String = "${singular}s"): String =
    "${formatNumber(count)} ${if (count == 1) singular else plural}"
