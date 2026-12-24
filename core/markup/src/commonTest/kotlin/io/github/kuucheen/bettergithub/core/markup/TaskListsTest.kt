package io.github.kuucheen.bettergithub.core.markup

import kotlin.test.Test
import kotlin.test.assertEquals

class TaskListsTest {
    private val markdown = """
        - [ ] first
          - [x] second
        ```
        - [ ] not a task
        ```
        1. [ ] third
        > - [ ] fourth
        * [X]
        - [ ]no space
        - [link](https://example.com)
    """.trimIndent()

    @Test
    fun checksTheRightTask() {
        assertEquals(markdown.replace("- [ ] first", "- [x] first"), setMarkdownTaskChecked(markdown, 0, true))
        assertEquals(markdown.replace("[x] second", "[ ] second"), setMarkdownTaskChecked(markdown, 1, false))
        assertEquals(markdown.replace("[ ] third", "[x] third"), setMarkdownTaskChecked(markdown, 2, true))
        assertEquals(markdown.replace("[ ] fourth", "[x] fourth"), setMarkdownTaskChecked(markdown, 3, true))
        assertEquals(markdown.replace("* [X]", "* [ ]"), setMarkdownTaskChecked(markdown, 4, false))
        assertEquals(markdown, setMarkdownTaskChecked(markdown, 5, true))
    }

    @Test
    fun keepsWindowsLineEnds() {
        assertEquals("- [x] a\r\n- [ ] b\r\n", setMarkdownTaskChecked("- [ ] a\r\n- [ ] b\r\n", 0, true))
    }

    @Test
    fun changesRenderedCheckboxes() {
        val html = """<li><input type="checkbox" id="" class="a"> a</li><li><input type="checkbox" class="a" checked=""> b</li>"""
        val checked = """<li><input type="checkbox" id="" class="a" checked=""> a</li><li><input type="checkbox" class="a" checked=""> b</li>"""
        val unchecked = """<li><input type="checkbox" id="" class="a"> a</li><li><input type="checkbox" class="a"> b</li>"""
        assertEquals(checked, setHtmlTaskChecked(html, 0, true))
        assertEquals(unchecked, setHtmlTaskChecked(html, 1, false))
        assertEquals(html, setHtmlTaskChecked(html, 2, true))
    }
}
