package io.github.kuucheen.bettergithub.feature.code.file

/** The selection after tapping the number of [line]: the first tap selects it, another one extends the range. */
fun selectLine(selected: IntRange?, line: Int): IntRange? = when {
    selected == null -> line..line
    line in selected -> null
    line < selected.first -> line..selected.last
    else -> selected.first..line
}

/** `L10` or `L10-L14`, as in the addresses of github.com. */
fun lineLabel(range: IntRange): String = if (range.first == range.last) "L${range.first}" else "L${range.first}-L${range.last}"
