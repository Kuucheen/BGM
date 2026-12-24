package io.github.kuucheen.bettergithub.core.markup.html

import com.fleeksoft.ksoup.nodes.Element

/** Reads the code that GitHub puts into tables line by line: suggested changes and excerpts from files. */
internal class CodeTables(private val inline: InlineParser) {
    fun suggestedChange(element: Element): Block.SuggestedChange {
        val lines = element.select("td.blob-code-inner").map { SuggestedLine(it.hasClass("blob-code-addition"), inline.parseCode(it)) }
        return Block.SuggestedChange(lines)
    }

    fun snippet(element: Element, links: LinkResolver): Block.Snippet {
        val header = element.children().first()
        val file = header?.selectFirst("a")
        val lines = element.select("tr").mapNotNull { row ->
            val code = row.selectFirst("td.blob-code") ?: return@mapNotNull null
            SnippetLine(row.selectFirst("td.blob-num")?.attr("data-line-number").orEmpty(), inline.parseCode(code))
        }
        return Block.Snippet(
            title = file?.text().orEmpty(),
            url = links.link(file?.attr("href").orEmpty()),
            subtitle = header?.children()?.lastOrNull()?.text().orEmpty(),
            lines = lines,
        )
    }
}
