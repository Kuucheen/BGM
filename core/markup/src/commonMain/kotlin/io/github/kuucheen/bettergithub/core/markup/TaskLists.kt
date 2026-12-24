package io.github.kuucheen.bettergithub.core.markup

private val fence = Regex("""^\s*(?:>\s*)*(?:[-*+]\s+|\d+[.)]\s+)*(`{3,}|~{3,})(.*)$""")
private val markdownTask = Regex("""^(\s*(?:>\s*)*(?:(?:[-*+]|\d+[.)])\s+)+\[)([ xX])(](?:\s.*|))$""")
private val htmlTask = Regex("""<input\b[^>]*\btype="checkbox"[^>]*>""")
private val checkedAttribute = Regex("""\s+checked(?:="[^"]*")?""")

/**
 * Checks or unchecks the task at [index] in Markdown, for saving what the user tapped in [GitHubHtml].
 * Returns the text unchanged if there is no such task.
 */
fun setMarkdownTaskChecked(markdown: String, index: Int, checked: Boolean): String {
    var openFence: String? = null
    var position = 0
    return markdown.split("\n").joinToString("\n") { line ->
        val marker = fence.find(line)
        val open = openFence
        when {
            open != null -> {
                val isEnd = marker != null && marker.groupValues[1].startsWith(open) && marker.groupValues[2].isBlank()
                if (isEnd) openFence = null
                line
            }
            marker != null && '`' !in marker.groupValues[2] -> {
                openFence = marker.groupValues[1]
                line
            }
            else -> {
                val task = markdownTask.find(line.removeSuffix("\r"))
                if (task == null || position++ != index) {
                    line
                } else {
                    val (before, _, after) = task.destructured
                    before + (if (checked) "x" else " ") + after + if (line.endsWith("\r")) "\r" else ""
                }
            }
        }
    }
}

/** Does the same as [setMarkdownTaskChecked] to rendered HTML, to show the change before GitHub has confirmed it. */
fun setHtmlTaskChecked(html: String, index: Int, checked: Boolean): String {
    val task = htmlTask.findAll(html).elementAtOrNull(index) ?: return html
    val unchecked = checkedAttribute.replace(task.value, "")
    return html.replaceRange(task.range, if (checked) unchecked.removeSuffix(">") + " checked=\"\">" else unchecked)
}
