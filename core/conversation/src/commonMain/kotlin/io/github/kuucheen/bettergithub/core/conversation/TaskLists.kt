package io.github.kuucheen.bettergithub.core.conversation

private val TASK = Regex("""^((?:\s*>)*\s*(?:(?:[-*+]|\d{1,9}[.)])\s+)+\[)([ xX])(](?:\s|$))""")
private val FENCE = Regex("""^(?:\s*>)*\s*(?:(?:[-*+]|\d{1,9}[.)])\s+)*(`{3,}|~{3,})(.*)$""")
private val CHECKBOX = Regex("""<input\b[^>]*\btask-list-item-checkbox\b[^>]*>""")
private val CHECKED = Regex("""\s+checked(?:="[^"]*")?""")

/**
 * Checks or unchecks the task list item at position [index] in Markdown, counting from 0 as GitHub does.
 * Returns null when there is no such item.
 */
internal fun setTaskChecked(markdown: String, index: Int, checked: Boolean): String? {
    var remaining = index
    var fence: String? = null
    val lines = markdown.split('\n').toMutableList()
    for (position in lines.indices) {
        val line = lines[position]
        val marker = FENCE.find(line)
        val open = fence
        if (open != null) {
            // Checkboxes inside code blocks are just text.
            if (marker != null && marker.groupValues[1].startsWith(open) && marker.groupValues[2].isBlank()) fence = null
            continue
        }
        if (marker != null && !(marker.groupValues[1].startsWith('`') && '`' in marker.groupValues[2])) {
            fence = marker.groupValues[1]
            continue
        }
        val task = TASK.find(line) ?: continue
        if (remaining-- > 0) continue
        lines[position] = task.groupValues[1] + (if (checked) "x" else " ") + line.substring(task.groupValues[1].length + 1)
        return lines.joinToString("\n")
    }
    return null
}

/** Changes the same checkbox in the rendered text, so that it can be shown before GitHub has rendered it again. */
internal fun setTaskCheckedInHtml(html: String, index: Int, checked: Boolean): String {
    val match = CHECKBOX.findAll(html).drop(index).firstOrNull() ?: return html
    val unchecked = match.value.replace(CHECKED, "")
    val changed = if (checked) unchecked.replaceFirst("<input", "<input checked=\"\"") else unchecked
    return html.replaceRange(match.range, changed)
}
