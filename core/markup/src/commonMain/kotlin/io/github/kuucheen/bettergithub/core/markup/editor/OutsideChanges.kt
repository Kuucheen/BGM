package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.ui.text.TextRange

/** Takes over [text] from outside and keeps the cursor next to the characters it was at. */
internal fun EditorText.withTextFromOutside(newText: String): EditorText {
    if (text.isEmpty()) return EditorText(newText)
    val shorter = minOf(text.length, newText.length)
    val prefix = text.commonPrefixWith(newText).length
    val suffix = text.commonSuffixWith(newText).length.coerceAtMost(shorter - prefix)
    fun move(position: Int) = when {
        position <= prefix && position < text.length -> position
        position >= text.length - suffix -> position + newText.length - text.length
        else -> newText.length - suffix
    }
    return EditorText(newText, TextRange(move(selection.start), move(selection.end)))
}

/**
 * Tells changes made elsewhere from the echo of what was typed, which can arrive late when the text takes a detour
 * through a view model.
 */
internal class OutsideChanges(private var lastSeen: String) {
    private val sent = ArrayDeque<String>()

    fun onTyped(text: String) {
        sent += text
    }

    /** Whether [text], which the editor was given, is something the user didn't type. */
    fun isFromOutside(text: String): Boolean {
        if (text == lastSeen) return false
        lastSeen = text
        val echo = sent.indexOf(text)
        if (echo < 0) sent.clear() else repeat(echo + 1) { sent.removeFirst() }
        return echo < 0
    }
}
