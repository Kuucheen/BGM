package io.github.kuucheen.bettergithub.feature.gists

import io.github.kuucheen.bettergithub.core.code.FileChange
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LineDiffTest {
    private fun patch(old: String, new: String) = formatPatch(editScript(splitLines(old), splitLines(new)))

    @Test
    fun showsChangedLinesWithContext() {
        val old = (1..12).joinToString("") { "line $it\n" }
        val new = old.replace("line 6\n", "line six\nline 6.5\n")
        val expected = """
            @@ -3,7 +3,8 @@
             line 3
             line 4
             line 5
            -line 6
            +line six
            +line 6.5
             line 7
             line 8
             line 9
        """.trimIndent()
        assertEquals(expected, patch(old, new))
    }

    @Test
    fun splitsDistantChangesIntoHunks() {
        val old = (1..30).joinToString("") { "$it\n" }
        val result = patch(old, old.replace("\n2\n", "\ntwo\n").replace("\n25\n", "\n"))
        assertEquals(listOf("@@ -1,5 +1,5 @@", "@@ -22,7 +22,6 @@"), result.lines().filter { it.startsWith("@@") })
    }

    @Test
    fun numbersNewAndDeletedFilesLikeGit() {
        assertEquals("@@ -0,0 +1,2 @@\n+a\n+b", patch("", "a\nb\n"))
        assertEquals("@@ -1 +0,0 @@\n-a", patch("a\n", ""))
    }

    @Test
    fun noticesAMissingLineBreakAtTheEnd() {
        assertEquals("@@ -1 +1 @@\n-a\n\\ No newline at end of file\n+a", patch("a", "a\n"))
    }

    @Test
    fun findsTheShortestWayBetweenRandomTexts() {
        val random = Random(42)
        repeat(300) {
            val old = List(random.nextInt(30)) { "${random.nextInt(6)}\n" }
            val new = List(random.nextInt(30)) { "${random.nextInt(6)}\n" }
            val edits = editScript(old, new)
            assertEquals(old, edits.filter { it.kind != EditKind.Insert }.map { it.line })
            assertEquals(new, edits.filter { it.kind != EditKind.Delete }.map { it.line })
            assertEquals(longestCommonSubsequence(old, new), edits.count { it.kind == EditKind.Keep })
        }
    }

    @Test
    fun givesUpOnTextsWithNothingInCommon() {
        val old = List(3_000) { "old $it\n" }
        val new = List(3_000) { "new $it\n" }
        val edits = editScript(old, new)
        assertEquals(6_000, edits.size)
        assertTrue(edits.none { it.kind == EditKind.Keep })
    }

    @Test
    fun recognizesRenamedFiles() {
        val text = (1..10).joinToString("") { "line $it\n" }
        val files = compareRevisions(
            old = listOf(FileVersion("a.txt", text), FileVersion("gone.txt", "other\n"), FileVersion("same.txt", "same")),
            new = listOf(FileVersion("b.txt", text + "more\n"), FileVersion("image.png", null), FileVersion("same.txt", "same")),
        )
        assertEquals(listOf("b.txt", "gone.txt", "image.png"), files.map { it.path })
        assertEquals(listOf(FileChange.Renamed, FileChange.Deleted, FileChange.Added), files.map { it.change })
        assertEquals("a.txt", files[0].previousPath)
        assertEquals(1 to 0, files[0].additions to files[0].deletions)
        assertNull(files[2].patch)
    }

    private fun longestCommonSubsequence(a: List<String>, b: List<String>): Int {
        val lengths = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in a.indices) for (j in b.indices) {
            lengths[i + 1][j + 1] = if (a[i] == b[j]) lengths[i][j] + 1 else maxOf(lengths[i][j + 1], lengths[i + 1][j])
        }
        return lengths[a.size][b.size]
    }
}
