package io.github.kuucheen.bettergithub.feature.pulls

import io.github.kuucheen.bettergithub.core.code.DiffFile
import io.github.kuucheen.bettergithub.core.code.FileChange
import io.github.kuucheen.bettergithub.feature.pulls.files.fileTree
import io.github.kuucheen.bettergithub.feature.pulls.files.withoutWhitespaceChanges
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class FilesTest {
    private fun file(path: String, patch: String? = null, additions: Int = 0, deletions: Int = 0) =
        DiffFile(path, change = FileChange.Modified, additions = additions, deletions = deletions, patch = patch)

    @Test
    fun foldersWithOneChildShareALine() {
        val rows = fileTree(listOf(file("src/main/kotlin/A.kt"), file("src/main/kotlin/b/B.kt"), file("README.md")))
        assertEquals(listOf("src/main/kotlin" to 0, "b" to 1, "B.kt" to 2, "A.kt" to 1, "README.md" to 0), rows.map { it.name to it.depth })
    }

    @Test
    fun collapsedFoldersHideTheirFiles() {
        assertEquals(listOf("src"), fileTree(listOf(file("src/A.kt"), file("src/B.kt")), setOf("src")).map { it.path })
    }

    @Test
    fun changesOfWhitespaceBecomeContext() {
        val patch = "@@ -1,3 +1,4 @@\n a\n-if (b)\n-c\n+  if (b)\n+d\n+e"
        val result = file("a.kt", patch, additions = 3, deletions = 2).withoutWhitespaceChanges()
        assertEquals("@@ -1,3 +1,4 @@\n a\n   if (b)\n-c\n+d\n+e", result.patch)
        assertEquals(2 to 1, result.additions to result.deletions)
    }

    @Test
    fun otherChangesStayAsTheyAre() {
        val file = file("a.kt", "@@ -1 +1 @@\n-a\n+b", additions = 1, deletions = 1)
        assertSame(file, file.withoutWhitespaceChanges())
    }
}
