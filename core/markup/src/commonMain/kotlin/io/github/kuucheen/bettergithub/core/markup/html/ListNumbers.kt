package io.github.kuucheen.bettergithub.core.markup.html

/**
 * The label of an item in an ordered list. [type] is the attribute of the same name. Without it GitHub counts nested
 * lists with Roman numerals, and the ones inside those with letters.
 */
internal fun numberLabel(number: Int, type: String, depth: Int): String {
    val label = when (type) {
        "1" -> "$number"
        "a" -> letters(number)
        "A" -> letters(number).uppercase()
        "i" -> romanNumeral(number)
        "I" -> romanNumeral(number).uppercase()
        else -> when (depth) {
            0 -> "$number"
            1 -> romanNumeral(number)
            else -> letters(number)
        }
    }
    return "$label."
}

private fun letters(number: Int): String {
    if (number < 1) return "$number"
    var rest = number
    return buildString {
        while (rest > 0) {
            insert(0, 'a' + (rest - 1) % 26)
            rest = (rest - 1) / 26
        }
    }
}

private val romanDigits = listOf(
    1000 to "m", 900 to "cm", 500 to "d", 400 to "cd", 100 to "c", 90 to "xc",
    50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i",
)

private fun romanNumeral(number: Int): String {
    if (number !in 1..3999) return "$number"
    var rest = number
    return buildString {
        romanDigits.forEach { (value, digits) ->
            while (rest >= value) {
                append(digits)
                rest -= value
            }
        }
    }
}
