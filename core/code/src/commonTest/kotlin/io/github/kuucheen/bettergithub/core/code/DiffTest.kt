package io.github.kuucheen.bettergithub.core.code

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiffTest {
    private val patch = """
        @@ -10,4 +10,5 @@ class Foo {
         a
        --- b
        +++ c
        +d

         e
        @@ -30 +31 @@
        -f
        \ No newline at end of file
        +g
    """.trimIndent()

    private fun file(
        patch: String?,
        change: FileChange = FileChange.Modified,
        path: String = "a.kt",
        additions: Int = 0,
        sha: String? = null,
    ) = DiffFile(path, null, change, additions, 0, patch, sha)

    @Test
    fun parsesPatches() {
        val expected = listOf(
            DiffLine(DiffLineKind.Hunk, "@@ -10,4 +10,5 @@ class Foo {", null, null),
            DiffLine(DiffLineKind.Context, "a", 10, 10),
            DiffLine(DiffLineKind.Deletion, "-- b", 11, null),
            DiffLine(DiffLineKind.Addition, "++ c", null, 11),
            DiffLine(DiffLineKind.Addition, "d", null, 12),
            DiffLine(DiffLineKind.Context, "", 12, 13),
            DiffLine(DiffLineKind.Context, "e", 13, 14),
            DiffLine(DiffLineKind.Hunk, "@@ -30 +31 @@", null, null),
            DiffLine(DiffLineKind.Deletion, "f", 30, null),
            DiffLine(DiffLineKind.NoNewline, "No newline at end of file", null, null),
            DiffLine(DiffLineKind.Addition, "g", null, 31),
        )
        assertEquals(expected, parsePatch(patch))
    }

    @Test
    fun ignoresHeadersAndOddInput() {
        val lines = parsePatch("diff --git a/x b/x\nindex 1..2\n--- a/x\n+++ b/x\n@@ -1 +1 @@\r\n-a\r\n+b\r\ndiff --git a/y b/y\n--- a/y\n")
        assertEquals(listOf("@@ -1 +1 @@", "a", "b"), lines.map { it.text })
        assertEquals(emptyList(), parsePatch(""))
        assertEquals(emptyList(), parsePatch("not a patch\n+a"))
        assertEquals(listOf(1, 2), parsePatch("@@ broken\n+a\n+b").mapNotNull { it.newLine })
    }

    @Test
    fun putsReplacedLinesNextToEachOther() {
        val rows = splitRows(parsePatch(patch))
        assertEquals(listOf(SplitRow(0, 0), SplitRow(1, 1), SplitRow(2, 3), SplitRow(null, 4), SplitRow(5, 5)), rows.take(5))
        assertEquals(listOf(SplitRow(7, 7), SplitRow(8, 10), SplitRow(9, null)), rows.drop(6))
    }

    @Test
    fun findsChangedWords() {
        val changes = assertNotNull(wordChanges("val foo = bar(1, 2)", "val foo = baz(1, 2, 3)"))
        assertEquals(listOf("bar"), changes.old.map("val foo = bar(1, 2)"::substring))
        assertEquals(listOf("baz", ", 3"), changes.new.map("val foo = baz(1, 2, 3)"::substring))
        assertNull(wordChanges("return null", "import foo.bar.Baz"))
        assertEquals(emptyList(), wordChanges("a = b", "a = b;")?.old)
    }

    @Test
    fun findsLinesForComments() {
        val lines = parsePatch(patch)
        assertEquals(DiffRange(DiffSide.Left, 11), commentRange(lines, 2..2))
        assertEquals(DiffRange(DiffSide.Right, 10, 12), commentRange(lines, 1..4))
        assertEquals(DiffRange(DiffSide.Left, 10, 11), commentRange(lines, 1..3, DiffSide.Left))
        assertNull(commentRange(lines, 0..0))
        assertEquals("a\n++ c\nd", file(patch).textOf(DiffRange(DiffSide.Right, 10, 12)))
        assertNull(file(patch).textOf(DiffRange(DiffSide.Right, 14, 20)))
        assertTrue(file(patch).contains(DiffSide.Left, 30))
    }

    @Test
    fun highlightsHunksThatStartInsideOfComments() {
        val lines = parsePatch("@@ -5,3 +5,3 @@\n  * Some for words\n  */\n-val a = 1\n+val a = 2")
        val highlighting = highlightDiff("a.kt", lines)
        val tokens = assertNotNull(highlighting.tokensOf(1))
        val first = tokens.tokens.firstEndingAfter(tokens.offset)
        assertEquals("Comment", tokens.tokens.type(first).name)
        assertEquals(listOf(8..8), highlighting.changedWordsOf(4))
    }

    @Test
    fun explainsFilesWithoutLines() {
        assertEquals("Binary file not shown.", file(null, path = "a.png").messageInsteadOfLines())
        assertEquals("Empty file.", file(null, FileChange.Added, sha = "e69de29bb2d1d6434b8b29ae775ad8c2e48c5391").messageInsteadOfLines())
        assertEquals("File renamed without changes.", file(null, FileChange.Renamed).messageInsteadOfLines())
        assertEquals("This diff is too large to be shown.", file(null, additions = 9000).messageInsteadOfLines())
        assertNull(file(patch).messageInsteadOfLines())
    }

    @Test
    fun shortensPaths() {
        assertEquals("a/b.kt", shortenPath("a/b.kt", 20))
        assertEquals("src/…/feature/Foo.kt", shortenPath("src/main/kotlin/io/github/feature/Foo.kt", 20))
        assertEquals("…/Foo.kt", shortenPath("some-long-folder/another-one/Foo.kt", 9))
        assertTrue(shortenPath("a/AVeryLongNameOfAFileThatNeverEnds.kt", 16).let { it.length == 16 && it.endsWith("Ends.kt") })
    }

    @Test
    fun countsSquares() {
        assertEquals(2 to 1, diffSquares(2, 1))
        assertEquals(4 to 1, diffSquares(1000, 1))
        assertEquals(2 to 2, diffSquares(50, 50))
        assertEquals(0 to 5, diffSquares(0, 80))
    }
}
