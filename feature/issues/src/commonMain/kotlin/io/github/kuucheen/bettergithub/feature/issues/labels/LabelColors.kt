package io.github.kuucheen.bettergithub.feature.issues.labels

import kotlin.random.Random

/** The colors github.com suggests for labels, in its order: strong ones first, then their pale versions. */
internal val LabelPalette = listOf(
    "b60205", "d93f0b", "fbca04", "0e8a16", "006b75", "1d76db", "0052cc", "5319e7",
    "e99695", "f9d0c4", "fef2c0", "c2e0c6", "bfdadc", "c5def5", "bfd4f2", "d4c5f9",
)

internal fun randomLabelColor(random: Random = Random): String = random.nextInt(0x1000000).toString(16).padStart(6, '0')

/** Turns `#D73`, `d73a4a` and the like into the six lowercase digits GitHub expects, or null when [text] is no color. */
internal fun parseLabelColor(text: String): String? {
    val digits = text.trim().removePrefix("#").lowercase()
    if (digits.any { it !in '0'..'9' && it !in 'a'..'f' }) return null
    return when (digits.length) {
        6 -> digits
        3 -> digits.map { "$it$it" }.joinToString("")
        else -> null
    }
}
