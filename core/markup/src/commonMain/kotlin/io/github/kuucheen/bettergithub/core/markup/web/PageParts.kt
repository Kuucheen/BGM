package io.github.kuucheen.bettergithub.core.markup.web

import io.github.kuucheen.bettergithub.core.markup.resources.Res

/** The files that every page is put together from. */
internal class PageParts(val styles: String, val script: String, private val loadFormulas: suspend () -> String) {
    private var formulas: String? = null

    /** What turns TeX into something browsers can draw. It is large, and few pages need it. */
    suspend fun formulas(): String = formulas ?: loadFormulas().also { formulas = it }

    companion object {
        private var parts: PageParts? = null

        suspend fun load(): PageParts = parts ?: PageParts(read("markdown.css") + read("page.css"), read("page.js")) { read("formulas.js") }
            .also { parts = it }

        private suspend fun read(name: String): String = Res.readBytes("files/readme/$name").decodeToString()
    }
}
