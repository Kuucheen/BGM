package io.github.kuucheen.bettergithub.feature.code.edit

import androidx.compose.ui.text.TextRange
import io.github.kuucheen.bettergithub.core.code.DiffLineKind
import io.github.kuucheen.bettergithub.core.code.parsePatch
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EditingTest {
    @Test
    fun writesPatchesLikeGit() {
        val old = (1..12).joinToString("") { "$it\n" }
        val new = old.replace("2\n3\n", "2\nx\n").replaceFirst("12\n", "12")
        assertEquals("@@ -1,6 +1,6 @@\n 1\n 2\n-3\n+x\n 4\n 5\n 6", unifiedPatch(old, old.replace("\n3\n", "\nx\n")))
        assertEquals("@@ -0,0 +1,1 @@\n+a", unifiedPatch("", "a\n"))
        assertEquals("@@ -1,1 +1,1 @@\n-a\n+a\n\\ No newline at end of file", unifiedPatch("a\n", "a"))
        assertNull(unifiedPatch(old, old))
        assertEquals(2, unifiedPatch(old, new)?.lines()?.count { it.startsWith("@@") })
    }

    @Test
    fun patchesContainBothVersions() {
        val random = Random(7)
        repeat(200) {
            val old = List(random.nextInt(0, 30)) { "${random.nextInt(6)}" }
            val new = old.filter { random.nextInt(4) > 0 }.flatMap { line -> if (random.nextInt(5) == 0) listOf(line, "new") else listOf(line) }
            // With this much context everything ends up in one hunk.
            val patch = unifiedPatch(old.joinToString("") { "$it\n" }, new.joinToString("") { "$it\n" }, context = 100) ?: return@repeat
            val lines = parsePatch(patch).filter { it.kind != DiffLineKind.Hunk }
            assertEquals(old, lines.filter { it.kind != DiffLineKind.Addition }.map { it.text })
            assertEquals(new, lines.filter { it.kind != DiffLineKind.Deletion }.map { it.text })
        }
    }

    @Test
    fun undoesAndRedoes() {
        fun state(text: String) = EditorState(text, TextRange(text.length))
        val history = EditHistory(state(""))
        history.record(state("a"))
        history.record(state("ab"))
        assertEquals("a", history.undo()?.text)
        assertEquals("", history.undo()?.text)
        assertNull(history.undo())
        assertEquals("a", history.redo()?.text)
        history.record(state("ax"))
        assertNull(history.redo())
        assertEquals("a", history.undo()?.text)
    }

    @Test
    fun arrowKeysKeepTheColumn() {
        val text = "long line\nab\n\nend"
        assertEquals(12, CursorDirection.Down.move(text, 5))
        assertEquals(2, CursorDirection.Up.move(text, 12))
        assertEquals(13, CursorDirection.Down.move(text, 12))
        assertEquals(10, CursorDirection.Up.move(text, 13))
        assertEquals(text.length, CursorDirection.Down.move(text, 15))
        assertEquals(0, CursorDirection.Up.move(text, 4))
        assertEquals(0, CursorDirection.Left.move(text, 0))
    }

    @Test
    fun findsTheIndentationOfAFile() {
        assertEquals("\t", indentationOf("func a() {\n\tb()\n\tc()\n}"))
        assertEquals("  ", indentationOf("/**\n * x\n */\na:\n  b:\n    c: 1"))
        assertEquals("    ", indentationOf("a"))
    }
}
