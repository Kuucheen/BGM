package io.github.kuucheen.bettergithub.core.markup.editor

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Texts are written with `‹` and `›` around the selection, or `|` for the cursor. */
class EditorTextTest {
    private fun editor(marked: String): EditorText {
        val cursor = marked.indexOf('|')
        if (cursor >= 0) return EditorText(marked.removeRange(cursor, cursor + 1), TextRange(cursor))
        val start = marked.indexOf('‹')
        return EditorText(marked.replace("‹", "").replace("›", ""), TextRange(start, marked.indexOf('›') - 1))
    }

    private fun EditorText.marked(): String =
        if (selection.collapsed) text.substring(0, start) + "|" + text.substring(start) else text.substring(0, start) + "‹" + selected + "›" + text.substring(end)

    private fun check(expected: String, before: String, change: EditorText.() -> EditorText) = assertEquals(expected, editor(before).change().marked())

    @Test
    fun boldAndItalic() {
        check("a **‹b›** c", "a ‹b› c") { toggleAround("**") }
        check("a ‹b› c", "a **‹b›** c") { toggleAround("**") }
        check("a ‹b› c", "a ‹**b**› c") { toggleAround("**") }
        check("some **‹word›**", "some wo|rd") { toggleAround("**") }
        check("**|**", "|") { toggleAround("**") }
        check("a **‹b›** c", "a‹ b ›c") { toggleAround("**") }
        check("***‹b›***", "**‹b›**") { toggleAround("*") }
    }

    @Test
    fun codeUsesBlocksForSeveralLines() {
        check("`‹a›`", "‹a›") { toggleCode() }
        check("x\n```|\na\nb\n```", "x‹a\nb›") { toggleCode() }
    }

    @Test
    fun links() {
        check("[text](‹url›)", "‹text›") { insertLink() }
        check("[|](url)", "|") { insertLink() }
        check("[|](https://example.com)", "‹https://example.com›") { insertLink() }
        check("![logo](‹url›)", "‹logo›") { insertImage() }
    }

    @Test
    fun mentionsStartAfterSpaces() {
        check("a @|", "a|") { insertTrigger('@') }
        check("a #|", "a |") { insertTrigger('#') }
    }

    @Test
    fun suggestionsSurviveBackticks() {
        check("Try\n```suggestion\n‹val a = 1›\n```", "Try|") { insertSuggestion("val a = 1") }
        check("````suggestion\n‹```›\n````", "|") { insertSuggestion("```") }
    }

    @Test
    fun linePrefixes() {
        check("> a|", "a|") { toggleLines(LinePrefix.Quote) }
        check("a|", "> a|") { toggleLines(LinePrefix.Quote) }
        check("x\n### a|b", "x\na|b") { toggleLines(LinePrefix.Heading) }
        check("a|", "## a|") { toggleLines(LinePrefix.Heading) }
        check("‹1. a\n2. b›", "‹a\nb›") { toggleLines(LinePrefix.Numbers) }
        check("‹a\nb›", "‹1. a\n2. b›") { toggleLines(LinePrefix.Numbers) }
        check("- [ ] |", "|") { toggleLines(LinePrefix.Tasks) }
    }

    @Test
    fun listsChangeTheirKind() {
        check("‹- [ ] a\n\n  - [ ] b›", "‹- a\n\n  1. b›") { toggleLines(LinePrefix.Tasks) }
        check("‹- a\n- b›", "‹- [ ] a\n- [x] b›") { toggleLines(LinePrefix.Bullets) }
    }

    private fun enter(marked: String): String? {
        val before = editor(marked)
        return before.replace(before.start, before.end, "\n").continueLine(before)?.marked()
    }

    @Test
    fun enterContinuesLists() {
        assertEquals("- a\n- |", enter("- a|"))
        assertEquals("  * a\n  * |b", enter("  * a|b"))
        assertEquals("9. a\n10. |", enter("9. a|"))
        assertEquals("- [x] a\n- [ ] |", enter("- [x] a|"))
        assertEquals("> a\n> |", enter("> a|"))
        assertNull(enter("a|"))
        assertNull(enter("    a|"))
    }

    @Test
    fun enterOnAnEmptyItemEndsTheList() {
        assertEquals("- a\n|", enter("- a\n- |"))
        assertEquals("1. a\n|", enter("1. a\n2. |"))
        assertEquals("|", enter("- [ ] |"))
    }

    @Test
    fun enterDoesNothingSpecialInCode() = assertNull(enter("```\n- a|"))

    @Test
    fun pastingLinesIsNotEnter() {
        val before = editor("- a|")
        assertNull(before.replace(3, 3, "b\n").continueLine(before))
    }

    @Test
    fun cursorStaysInPlaceWhenTextChangesOutside() {
        assertEquals("draft|", editor("|").withTextFromOutside("draft").marked())
        assertEquals("Hello wo|rld", editor("wo|rld").withTextFromOutside("Hello world").marked())
        assertEquals("a|b and more", editor("a|b").withTextFromOutside("ab and more").marked())
        assertEquals("ab and more|", editor("ab|").withTextFromOutside("ab and more").marked())
        assertEquals("|", editor("sent|").withTextFromOutside("").marked())
        assertEquals("aa|", editor("aaa|").withTextFromOutside("aa").marked())
    }

    @Test
    fun lateEchoesAreNotChanges() {
        val changes = OutsideChanges("")
        changes.onTyped("a")
        changes.onTyped("ab")
        assertFalse(changes.isFromOutside(""))
        assertFalse(changes.isFromOutside("a"))
        assertFalse(changes.isFromOutside("ab"))
        assertTrue(changes.isFromOutside(""))
        assertTrue(changes.isFromOutside("ab"))
    }
}
