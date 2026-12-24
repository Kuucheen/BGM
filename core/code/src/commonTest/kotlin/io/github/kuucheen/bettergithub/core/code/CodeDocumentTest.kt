package io.github.kuucheen.bettergithub.core.code

import kotlin.test.Test
import kotlin.test.assertEquals

class CodeDocumentTest {
    private fun rowsOf(document: CodeDocument) =
        List(document.rowCount) { document.lineOf(it) to document.text.substring(document.startOf(it), document.endOf(it)) }

    @Test
    fun splitsLines() {
        assertEquals(listOf(1 to "a", 2 to "", 3 to "b"), rowsOf(CodeDocument("a\r\n\nb\n")))
        assertEquals(listOf(1 to "a", 2 to "b"), rowsOf(CodeDocument("a\nb")))
        assertEquals(0, CodeDocument("").rowCount)
    }

    @Test
    fun showsLongLinesInParts() {
        val document = CodeDocument("a\n" + "b".repeat(2 * MAX_ROW_LENGTH + 5) + "\nc")
        assertEquals(listOf(1, MAX_ROW_LENGTH, MAX_ROW_LENGTH, 5, 1), rowsOf(document).map { it.second.length })
        assertEquals(listOf(1, 2, 2, 2, 3), rowsOf(document).map { it.first })
        assertEquals(3, document.lineCount)
        assertEquals(3, document.rowOf(line = 2, column = 2 * MAX_ROW_LENGTH + 1))
        assertEquals(4, document.rowOf(line = 3))
    }

    @Test
    fun extractsLines() {
        assertEquals("b\nc", linesOf("a\nb\nc\nd\n", 2..3))
        assertEquals("d", linesOf("a\nb\nc\nd\n", 4..9))
        assertEquals("", linesOf("a", 2..3))
    }

    @Test
    fun countsColumns() {
        assertEquals(5, columnsOf("a\tb", 0, 3))
        assertEquals(4, columnsOf("漢字", 0, 2))
    }

    @Test
    fun findsText() {
        assertEquals(listOf(CodeMatch(1, 0, 2), CodeMatch(3, 1, 3), CodeMatch(3, 4, 6)), findInCode("Ab\n\ncab ab", "ab"))
        assertEquals(emptyList(), findInCode("a", ""))
    }
}
